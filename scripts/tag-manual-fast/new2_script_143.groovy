// Tag Replacement dicentang/dibatal: tampilkan/sembunyikan "Replace Tag" saja; field order dikosongkan ulang
def on = self ? true : false
setElementVisible('replacetagid', on)
setElementValue('replacetagid', null)
setElementValue('tsproductionorderid', null)
setElementValue('tsproductionorderid_idno', null)
setElementValue('itemcode', null)
setElementValue('itemname', null)
setElementValue('quantityperbox', null)
setElementValue('prodorderqty', null)
setElementValue('reminderqty', null)
setElementValue('quantity', null)

// Tag Replacement: Quantity Tag (jumlah tag) selalu 1 dan terkunci; isi tag pengganti diatur lewat Quantity Process
// (terisi dari tag asal saat Replace Tag dipilih). Tag No (mode manual) tidak berlaku: nomor -R<n> otomatis.
def manualNow = header.ismanualtag?.id ? true : false
setElementVisible('tagno', manualNow && !on)
setElementValue('tagno', null)
setElementReadonly('quantity', manualNow || on)
if (manualNow || on) {
    setElementValue('quantity', 1)
}
