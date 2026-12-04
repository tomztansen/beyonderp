// ON_CHANGE serialno pada detail sertifikat Hardness (scope baris): Product Code (tampilan), Heat No, HT Heat No, Hardness 1-3.
// Diputar ulang setiap baris dibuka -> idempoten, tanpa dialog; baris tersimpan yang serialnya tidak berubah tidak disentuh.
def sn = row.serialno ? row.serialno.toString().trim() : ''
if (row.id && sn && db.getValue("SELECT serialno FROM tdcerthrd WHERE id = ?", row.id) == sn) return
def found = !sn ? [] : db.queryForList('''
    SELECT i.itemcode, s.castinghardness1 h1, s.castinghardness2 h2, s.castinghardness3 h3,
           (SELECT m.batchid FROM tdbook b JOIN thbook hb ON hb.id = b.thbookid JOIN msspectro m ON m.id = hb.heatid
             WHERE b.tagid = t.thproductiontagid ORDER BY hb.id DESC LIMIT 1) heat,
           (SELECT hb.hthardno FROM tdbook b JOIN thbook hb ON hb.id = b.thbookid JOIN mhresource r ON r.id = hb.resourceid JOIN mdlookup l ON l.id = r.msresourceid
             WHERE b.serialid = s.id AND l.name = 'Foundry - Heat Treatment' ORDER BY hb.bookdate DESC, hb.id DESC LIMIT 1) hthardno
      FROM tsproductionserial s
      LEFT JOIN tdproductiontag t ON t.tsproductionserialid = s.id
      LEFT JOIN thproductiontag h ON h.id = t.thproductiontagid
      LEFT JOIN tsproductionorder o ON o.id = h.tsproductionorderid
      LEFT JOIN msitem i ON i.id = o.itemid
     WHERE s.idno = ?''', sn)
def d = found ? found[0] : null
row.itemcode = d?.itemcode
row.heatno = d?.heat
row.hthardno = d?.hthardno
row.hardness1 = d?.h1
row.hardness2 = d?.h2
row.hardness3 = d?.h3
