// CERT_ANA_DET - ON_CHANGE serialno (scope baris). Heat + 10 elemen langsung tampil saat serial diketik.
// Diputar ulang setiap baris dibuka -> idempoten, tanpa dialog; baris tersimpan yang serialnya tidak berubah tidak disentuh.
def sn = row.serialno ? row.serialno.toString().trim() : ''
def els = ['c', 'si', 's', 'p', 'mn', 'ni', 'cr', 'mo', 'cu', 'al']
if (row.id && sn && db.getValue("SELECT serialno FROM tdcertana WHERE id = ?", row.id) == sn) return

// Product Code serial (dari job/order-nya); kolom tampilan saja, tidak disimpan
row.itemcode = !sn ? null : db.getValue('''
    SELECT i.itemcode FROM tsproductionserial s
      JOIN tdproductiontag t ON t.tsproductionserialid = s.id
      JOIN thproductiontag h ON h.id = t.thproductiontagid
      JOIN tsproductionorder o ON o.id = h.tsproductionorderid
      JOIN msitem i ON i.id = o.itemid
     WHERE s.idno = ?''', sn)

def d = null
if (sn) {
    def sql = '''
    WITH heat AS (SELECT hb.heatid
                    FROM tsproductionserial s
                    JOIN tdproductiontag t ON t.tsproductionserialid = s.id
                    JOIN tdbook b ON b.tagid = t.thproductiontagid
                    JOIN thbook hb ON hb.id = b.thbookid
                   WHERE s.idno = ? AND hb.heatid IS NOT NULL ORDER BY hb.id DESC LIMIT 1)
    SELECT m0.batchid heat,
           max(m.result) FILTER (WHERE upper(m.element) = 'C') el_c, max(m.result) FILTER (WHERE upper(m.element) = 'SI') el_si,
           max(m.result) FILTER (WHERE upper(m.element) = 'S') el_s, max(m.result) FILTER (WHERE upper(m.element) = 'P') el_p,
           max(m.result) FILTER (WHERE upper(m.element) = 'MN') el_mn, max(m.result) FILTER (WHERE upper(m.element) = 'NI') el_ni,
           max(m.result) FILTER (WHERE upper(m.element) = 'CR') el_cr, max(m.result) FILTER (WHERE upper(m.element) = 'MO') el_mo,
           max(m.result) FILTER (WHERE upper(m.element) = 'CU') el_cu, max(m.result) FILTER (WHERE upper(m.element) = 'AL') el_al
      FROM heat JOIN msspectro m0 ON m0.id = heat.heatid JOIN msspectro m ON m.batchid = m0.batchid
     GROUP BY m0.batchid
    '''
    def r = db.queryForList(sql, sn)
    d = r ? r[0] : null
}
row.heatno = d ? d.heat : null
els.each { e -> row[e] = d ? d["el_" + e] : null }
