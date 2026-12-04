// CERT_ANA - BEFORE_SAVE (scope action). Satu query untuk SEMUA serial sertifikat (bukan satu per satu).
// DIBLOKIR : serial kosong/ganda, tidak ditemukan, belum sampai QC, ada reject, produk beda dengan header, heat/kimia tidak ada.
// PERINGATAN (tidak memblokir): serial dari OC lain, kimia heat di luar spesifikasi.
// Snapshot heat + 10 elemen diisi dari msspectro untuk baris BARU atau yang serialnya diganti (baris lama tidak ikut berubah).
def rows = getElementValue("tdcertana", false)
if (!rows) {
    showError("Certificate", "Add at least one serial number.")
    return false
}
def serials = rows.collect { (it.serialno ?: '').toString().trim() }
if (serials.any { !it }) {
    showError("Certificate", "Serial number must not be empty.")
    return false
}
def dups = serials.findAll { s -> serials.count(s) > 1 }.unique()
if (dups) {
    showError("Certificate", "Duplicate serial number: " + dups.join(", "))
    return false
}

// nilai header berupa SmartHeaderNode (toString = "[id:.., value:..]"): bungkusnya WAJIB dibuka dengan plain()
def hdrItem = header.item_id != null ? "${plain(header.item_id)}".trim() : ''
def hdrCode = header.itemcode != null ? "${plain(header.itemcode)}".trim() : ''
def hdrOc = header.salesid != null ? "${plain(header.salesid)}".trim() : ''
def hdrId = header.id != null ? plain(header.id) : null

def sql = '''
WITH ser AS (SELECT s.id, s.idno FROM tsproductionserial s WHERE s.idno IN (@IN@)),
tg AS (SELECT s.id sid, s.idno, h.tsproductionorderid ordid, t.thproductiontagid tagid
         FROM ser s JOIN tdproductiontag t ON t.tsproductionserialid = s.id JOIN thproductiontag h ON h.id = t.thproductiontagid),
heat AS (SELECT DISTINCT ON (tg.idno) tg.idno, hb.heatid
           FROM tg JOIN tdbook b ON b.tagid = tg.tagid JOIN thbook hb ON hb.id = b.thbookid
          WHERE hb.heatid IS NOT NULL ORDER BY tg.idno, hb.id DESC),
chem AS (SELECT m0.id heatid, m.batchid, max(m.materialcode) matcode,
                max(m.result) FILTER (WHERE upper(m.element) = 'C') el_c, max(m.result) FILTER (WHERE upper(m.element) = 'SI') el_si,
                max(m.result) FILTER (WHERE upper(m.element) = 'S') el_s, max(m.result) FILTER (WHERE upper(m.element) = 'P') el_p,
                max(m.result) FILTER (WHERE upper(m.element) = 'MN') el_mn, max(m.result) FILTER (WHERE upper(m.element) = 'NI') el_ni,
                max(m.result) FILTER (WHERE upper(m.element) = 'CR') el_cr, max(m.result) FILTER (WHERE upper(m.element) = 'MO') el_mo,
                max(m.result) FILTER (WHERE upper(m.element) = 'CU') el_cu, max(m.result) FILTER (WHERE upper(m.element) = 'AL') el_al,
                bool_and(coalesce(m.status, '') IN ('PASS', 'AUTO PASS')) spec_ok
           FROM heat JOIN msspectro m0 ON m0.id = heat.heatid JOIN msspectro m ON m.batchid = m0.batchid GROUP BY m0.id, m.batchid)
SELECT s.idno,
       EXISTS (SELECT 1 FROM tdbook b LEFT JOIN mdlookup nl ON nl.id = b.nextresourceid
                WHERE b.serialid = s.id AND (b.next = 999 OR b.resourcename ILIKE '%QC%' OR nl.code ILIKE '%QC%')) qc_reached,
       (SELECT coalesce(sum(b.accumulatedrejectqty), 0) FROM tdbook b WHERE b.serialid = s.id) reject_qty,
       o.itemid item_id, oi.itemcode item_code, l.salesid oc, chem.batchid heat, chem.spec_ok,
       chem.el_c, chem.el_si, chem.el_s, chem.el_p, chem.el_mn, chem.el_ni, chem.el_cr, chem.el_mo, chem.el_cu, chem.el_al
  FROM ser s
  LEFT JOIN tg ON tg.sid = s.id
  LEFT JOIN tsproductionorder o ON o.id = tg.ordid
  LEFT JOIN msitem oi ON oi.id = o.itemid
  LEFT JOIN tssalesline l ON l.id = o.tssaleslineid
  LEFT JOIN heat ON heat.idno = s.idno
  LEFT JOIN chem ON chem.heatid = heat.heatid
'''.replace('@IN@', serials.collect { '?' }.join(','))
def byNo = db.queryForList(sql, *serials).collectEntries { [(it.idno): it] }

def blocked = []
def warn = []
serials.each { sn ->
    def d = byNo[sn]
    if (!d) { blocked << "${sn}: serial not found"; return }
    if (!d.qc_reached) blocked << "${sn}: has not reached Final QC"
    if (d.reject_qty > 0) blocked << "${sn}: has rejected quantity"
    if (hdrItem && d.item_id != null && "${d.item_id}" != hdrItem) blocked << "${sn}: product ${d.item_code ?: d.item_id} differs from the certificate product ${hdrCode ?: hdrItem}"
    if (!d.heat) blocked << "${sn}: no heat / chemistry found"
    if (hdrOc && d.oc && d.oc != hdrOc) warn << "${sn}: belongs to ${d.oc}, not ${hdrOc}"
    if (d.heat && d.spec_ok == false) warn << "${sn}: heat ${d.heat} has chemistry out of specification"
}
if (blocked) {
    showError("Certificate", blocked.join("\n"))
    return false
}
if (warn) showError("Warning", warn.join("\n"))

// snapshot: hanya baris baru / serial diganti
def saved = [:]
if (hdrId) {
    db.queryForList("SELECT id, serialno FROM tdcertana WHERE thcertanaid = ?", hdrId).each { saved[it.id] = it.serialno }
}
def els = ['c', 'si', 's', 'p', 'mn', 'ni', 'cr', 'mo', 'cu', 'al']
rows.eachWithIndex { r, i ->
    if (r.id && saved[r.id] == serials[i]) return
    def d = byNo[serials[i]]
    r.heatno = d.heat
    els.each { e -> r[e] = d["el_" + e] }
}
return true
