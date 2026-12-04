// Tag terpilih di Replace Tag: isi field order dari tag itu. Isi tag pengganti = Quantity Process, terisi isi tag asal (tetap bisa diedit);
// Quantity Tag (jumlah tag) selalu 1 dan terkunci.
if (!self) {
    setElementValue('tsproductionorderid', null)
    setElementValue('tsproductionorderid_idno', null)
    setElementValue('itemcode', null)
    setElementValue('itemname', null)
    setElementValue('quantityperbox', null)
    setElementValue('prodorderqty', null)
    setElementValue('reminderqty', null)
    return
}
setElementValue('tsproductionorderid', self.tsproductionorderid)
setElementValue('tsproductionorderid_idno', self.prodno)
setElementValue('itemcode', self.itemcode)
setElementValue('itemname', self.itemname)
setElementValue('quantityperbox', self.quantity != null ? new BigDecimal(self.quantity.toString()).setScale(0, java.math.RoundingMode.CEILING).intValue() : null)
setElementValue('prodorderqty', self.prodorderqty)
setElementValue('reminderqty', self.reminderqty)
setElementValue('quantity', 1)
