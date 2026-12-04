// Checkbox "Manual Tag No" diubah user (hanya terjadi bila checkbox tidak readonly):
// tampilkan/sembunyikan Tag No, kunci Quantity Tag = 1 saat manual.
def on = self ? true : false
setElementVisible('tagno', on)
setElementValue('tagno', null)
setElementReadonly('quantity', on)
if (on) {
    setElementValue('quantity', 1)
}
