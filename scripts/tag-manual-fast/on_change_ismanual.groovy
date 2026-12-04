// Checkbox "Manual Tag No" diubah user (hanya terjadi bila checkbox tidak readonly):
// tampilkan/sembunyikan Tag No, kunci Quantity Tag = 1 saat manual. Tag Replacement dicentang = tidak berlaku.
def on = self ? true : false
def repl = header.isreplacement?.id ? true : false
setElementVisible('tagno', on && !repl)
setElementValue('tagno', null)
setElementReadonly('quantity', on && !repl)
if (on && !repl) {
    setElementValue('quantity', 1)
}
