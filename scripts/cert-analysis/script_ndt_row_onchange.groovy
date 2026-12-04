// ON_CHANGE serialno pada detail sertifikat MPI & UT (scope baris): Product Code (tampilan) dan Heat No.
// Diputar ulang setiap baris dibuka -> idempoten, tanpa dialog; baris tersimpan yang serialnya tidak berubah tidak disentuh.
def sn = row.serialno ? row.serialno.toString().trim() : ''
if (row.id && sn && db.getValue("SELECT serialno FROM @DET@ WHERE id = ?", row.id) == sn) return
row.itemcode = !sn ? null : db.getValue('''
    SELECT i.itemcode FROM tsproductionserial s
      JOIN tdproductiontag t ON t.tsproductionserialid = s.id
      JOIN thproductiontag h ON h.id = t.thproductiontagid
      JOIN tsproductionorder o ON o.id = h.tsproductionorderid
      JOIN msitem i ON i.id = o.itemid
     WHERE s.idno = ?''', sn)
row.heatno = !sn ? null : db.getValue('''
    SELECT m.batchid FROM tsproductionserial s
      JOIN tdproductiontag t ON t.tsproductionserialid = s.id
      JOIN tdbook b ON b.tagid = t.thproductiontagid
      JOIN thbook hb ON hb.id = b.thbookid
      JOIN msspectro m ON m.id = hb.heatid
     WHERE s.idno = ? ORDER BY hb.id DESC LIMIT 1''', sn)
