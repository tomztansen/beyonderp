// SAKLAR MODE NOMOR TAG (ubah HANYA baris di bawah ini):
//   true  = nomor tag diketik user (Tag No), 1 tag per generate, Quantity Tag terkunci 1
//   false = nomor tag digenerate sistem (cara lama), Quantity Tag bebas, Tag No disembunyikan
def manualMode = true

setElementValue('ismanualtag', manualMode)
setElementVisible('tagno', manualMode)
setElementValue('tagno', null)
setElementReadonly('quantity', manualMode)
if (manualMode) {
    setElementValue('quantity', 1)
}
