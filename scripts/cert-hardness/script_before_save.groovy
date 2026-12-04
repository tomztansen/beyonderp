// BEFORE_SAVE Certificate of Hardness (axis Tr021). Aturan serial sama dengan sertifikat Analysis / MPI / UT, ditambah data hardness.
// DIBLOKIR: serial kosong/ganda, tidak ditemukan, belum sampai QC, ada reject, produk beda dengan header, tanpa heat, tanpa Hardness 1.
// PERINGATAN: serial dari OC lain, tanpa HT Heat No.
// nilai header berupa SmartHeaderNode: bungkusnya dibuka dengan plain()
def hdrId = header.id != null ? plain(header.id) : null
def rows = getElementValue("tdcerthrd", false)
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
WITH ser AS (SELECT s.id, s.idno, s.castinghardness1 h1, s.castinghardness2 h2, s.castinghardness3 h3 FROM tsproductionserial s WHERE s.idno IN (@IN@)),
tg AS (SELECT s.id sid, s.idno, h.tsproductionorderid ordid, t.thproductiontagid tagid
         FROM ser s JOIN tdproductiontag t ON t.tsproductionserialid = s.id JOIN thproductiontag h ON h.id = t.thproductiontagid),
heat AS (SELECT DISTINCT ON (tg.idno) tg.idno, m.batchid
           FROM tg JOIN tdbook b ON b.tagid = tg.tagid JOIN thbook hb ON hb.id = b.thbookid JOIN msspectro m ON m.id = hb.heatid
          ORDER BY tg.idno, hb.id DESC),
ht AS (SELECT DISTINCT ON (b.serialid) b.serialid, hb.hthardno
         FROM tdbook b JOIN thbook hb ON hb.id = b.thbookid JOIN mhresource r ON r.id = hb.resourceid JOIN mdlookup l ON l.id = r.msresourceid
        WHERE b.serialid IN (SELECT id FROM ser) AND l.name = 'Foundry - Heat Treatment'
        ORDER BY b.serialid, hb.bookdate DESC, hb.id DESC)
SELECT s.idno, s.h1, s.h2, s.h3, ht.hthardno, heat.batchid heat,
       EXISTS (SELECT 1 FROM tdbook b LEFT JOIN mdlookup nl ON nl.id = b.nextresourceid
                WHERE b.serialid = s.id AND (b.next = 999 OR b.resourcename ILIKE '%QC%' OR nl.code ILIKE '%QC%')) qc_reached,
       (SELECT coalesce(sum(b.accumulatedrejectqty), 0) FROM tdbook b WHERE b.serialid = s.id) reject_qty,
       o.itemid item_id, oi.itemcode item_code, l.salesid oc
  FROM ser s
  LEFT JOIN tg ON tg.sid = s.id
  LEFT JOIN tsproductionorder o ON o.id = tg.ordid
  LEFT JOIN msitem oi ON oi.id = o.itemid
  LEFT JOIN tssalesline l ON l.id = o.tssaleslineid
  LEFT JOIN heat ON heat.idno = s.idno
  LEFT JOIN ht ON ht.serialid = s.id
'''.replace('@IN@', serials.collect { '?' }.join(','))
def byNo = db.queryForList(sql, *serials).collectEntries { [(it.idno): it] }

// nilai tersimpan dipertahankan untuk baris lama yang serialnya tidak berubah (salinan saat sertifikat dibuat)
def saved = [:]
if (hdrId) {
    db.queryForList("SELECT id, serialno FROM tdcerthrd WHERE thcerthrdid = ?", hdrId).each { saved[it.id] = it.serialno }
}

def blocked = []
def warn = []
rows.eachWithIndex { r, i ->
    def sn = serials[i]
    def d = byNo[sn]
    if (!d) { blocked << "${sn}: serial not found".toString(); return }
    if (!d.qc_reached) blocked << "${sn}: has not reached Final QC".toString()
    if (d.reject_qty > 0) blocked << "${sn}: has rejected quantity".toString()
    if (hdrItem && d.item_id != null && "${d.item_id}" != hdrItem) blocked << "${sn}: product ${d.item_code ?: d.item_id} differs from the certificate product ${hdrCode ?: hdrItem}".toString()
    if (!d.heat) blocked << "${sn}: no heat found".toString()
    if (d.h1 == null) blocked << "${sn}: no hardness recorded (use Hardness Entry)".toString()
    if (hdrOc && d.oc && d.oc != hdrOc) warn << "${sn}: belongs to ${d.oc}, not ${hdrOc}".toString()
    if (!d.hthardno) warn << "${sn}: no HT Heat No".toString()
}
if (blocked) {
    showError("Certificate", blocked.join("\n"))
    return false
}
if (warn) showError("Warning", warn.join("\n"))

rows.eachWithIndex { r, i ->
    if (r.id && saved[r.id] == serials[i]) return
    def d = byNo[serials[i]]
    r.heatno = d.heat
    r.hthardno = d.hthardno
    r.hardness1 = d.h1
    r.hardness2 = d.h2
    r.hardness3 = d.h3
}
return true
