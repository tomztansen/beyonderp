// SAKLAR MODE NOMOR TAG (ubah HANYA baris 'def manualMode' di bawah ini):
//   true  = nomor tag diketik user (Tag No tampil), 1 tag per generate, Quantity Tag terkunci
//   false = nomor tag digenerate sistem (cara lama), Quantity Tag bebas, Tag No disembunyikan
// Script ini jalan setiap Production Order dipilih, jadi tidak bergantung pada tombol Add / ON_LOAD_NEW.
def manualMode = true
// Tag Replacement: nomor -R<n> otomatis (Tag No tidak berlaku); Quantity Tag tetap terkunci 1
def repl = header.isreplacement?.id ? true : false
def manualOn = manualMode && !repl
setElementValue('ismanualtag', manualMode)
setElementVisible('tagno', manualOn)
setElementReadonly('quantity', manualMode || repl)
// Production Order dipilih: 1 tag berisi seluruh sisa order. Sisa 0 / order dikosongkan = Quantity & Quantity Process dikosongkan.
def row = lov('tsproductionorderid')
def rem = (row != null && row.qty_reminder != null) ? new BigDecimal(row.qty_reminder.toString()) : BigDecimal.ZERO
if (rem > 0) {
    setElementValue('quantity', 1)
    setElementValue('quantityperbox', rem.setScale(0, java.math.RoundingMode.CEILING).intValue())
} else {
    setElementValue('quantity', 1)
    setElementValue('quantityperbox', 0)
}
