// BEFORE_SAVE sertifikat MPI & UT (satu berkas; nama tabel header/detail diisi skrip pemasang).
// Nomor diketik user dan tidak boleh ganda. Aturan serial sama dengan sertifikat Analysis:
// DIBLOKIR: serial kosong/ganda, tidak ditemukan, belum sampai QC, ada reject, produk beda dengan header, tanpa heat.
// PERINGATAN: serial dari OC lain, heat dengan kimia di luar spesifikasi.
// nilai header berupa SmartHeaderNode: bungkusnya WAJIB dibuka dengan plain()
def hdrId = header.id != null ? plain(header.id) : null
def certNo = header.idno != null && plain(header.idno) != null ? "${plain(header.idno)}".trim() : ''
if (!certNo) {
    showError("Certificate", "Certificate No is required.")
    return false
}
def sameNo = hdrId ?
    db.queryForList("SELECT id FROM @HEAD@ WHERE upper(trim(idno)) = upper(?) AND id <> ?", certNo, hdrId) :
    db.queryForList("SELECT id FROM @HEAD@ WHERE upper(trim(idno)) = upper(?)", certNo)
if (sameNo) {
    showError("Certificate", "Certificate No " + certNo + " already exists.")
    return false
}

def rows = getElementValue("@DET@", false)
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

def hdrItem = header.item_id != null ? "${plain(header.item_id)}".trim() : ''
def hdrCode = header.itemcode != null ? "${plain(header.itemcode)}".trim() : ''
def hdrOc = header.salesid != null ? "${plain(header.salesid)}".trim() : ''

def sql = '''
WITH ser AS (SELECT s.id, s.idno FROM tsproductionserial s WHERE s.idno IN (@IN@)),
tg AS (SELECT s.id sid, s.idno, h.tsproductionorderid ordid, t.thproductiontagid tagid
         FROM ser s JOIN tdproductiontag t ON t.tsproductionserialid = s.id JOIN thproductiontag h ON h.id = t.thproductiontagid),
heat AS (SELECT DISTINCT ON (tg.idno) tg.idno, hb.heatid
           FROM tg JOIN tdbook b ON b.tagid = tg.tagid JOIN thbook hb ON hb.id = b.thbookid
          WHERE hb.heatid IS NOT NULL ORDER BY tg.idno, hb.id DESC),
chem AS (SELECT m0.id heatid, m0.batchid, bool_and(coalesce(m.status, '') IN ('PASS', 'AUTO PASS')) spec_ok
           FROM heat JOIN msspectro m0 ON m0.id = heat.heatid JOIN msspectro m ON m.batchid = m0.batchid GROUP BY m0.id, m0.batchid)
SELECT s.idno,
       EXISTS (SELECT 1 FROM tdbook b LEFT JOIN mdlookup nl ON nl.id = b.nextresourceid
                WHERE b.serialid = s.id AND (b.next = 999 OR b.resourcename ILIKE '%QC%' OR nl.code ILIKE '%QC%')) qc_reached,
       (SELECT coalesce(sum(b.accumulatedrejectqty), 0) FROM tdbook b WHERE b.serialid = s.id) reject_qty,
       o.itemid item_id, oi.itemcode item_code, l.salesid oc, chem.batchid heat, chem.spec_ok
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
    if (!d.heat) blocked << "${sn}: no heat found"
    if (hdrOc && d.oc && d.oc != hdrOc) warn << "${sn}: belongs to ${d.oc}, not ${hdrOc}"
    if (d.heat && d.spec_ok == false) warn << "${sn}: heat ${d.heat} has chemistry out of specification"
}
if (blocked) {
    showError("Certificate", blocked.join("\n"))
    return false
}
if (warn) showError("Warning", warn.join("\n"))

// heat disimpan hanya untuk baris baru / serial diganti
def saved = [:]
if (hdrId) {
    db.queryForList("SELECT id, serialno FROM @DET@ WHERE @HEAD@id = ?", hdrId).each { saved[it.id] = it.serialno }
}
rows.eachWithIndex { r, i ->
    if (r.id && saved[r.id] == serials[i]) return
    r.heatno = byNo[serials[i]].heat
}
return true
