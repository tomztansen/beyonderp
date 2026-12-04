// SAKLAR MODE NOMOR TAG (ubah HANYA baris 'def manualMode' di bawah ini):
//   true  = nomor tag diketik user (Tag No tampil), 1 tag per generate, Quantity Tag terkunci
//   false = nomor tag digenerate sistem (cara lama), Quantity Tag bebas, Tag No disembunyikan
// Script ini jalan setiap Production Order dipilih, jadi tidak bergantung pada tombol Add / ON_LOAD_NEW.
def manualMode = true
// Tag Replacement memakai nomor -R<n> otomatis dan Quantity Tag manual: kunci & Tag No tidak berlaku saat dicentang
def manualOn = manualMode && !(header.isreplacement?.id ? true : false)
setElementValue('ismanualtag', manualMode)
setElementVisible('tagno', manualOn)
setElementReadonly('quantity', manualOn)
