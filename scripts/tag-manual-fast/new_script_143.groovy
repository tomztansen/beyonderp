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

// Mode nomor tag manual: Tag Replacement memakai nomor -R<n> otomatis dan Quantity Tag diinput manual,
// jadi Tag No disembunyikan & Quantity Tag dibuka saat dicentang; kembali ke mode manual saat dilepas.
def manualNow = header.ismanualtag?.id ? true : false
setElementVisible('tagno', manualNow && !on)
setElementValue('tagno', null)
setElementReadonly('quantity', manualNow && !on)
if (manualNow && !on) {
    setElementValue('quantity', 1)
}
