// BEFORE_SAVE Hardness Entry: nilai hardness di luar spesifikasi DITOLAK (keputusan Tommy 3 Des 2026).
// Spesifikasi = sales line dulu, lalu data produk. Bentuk: "321-375 BHN" (rentang) atau "620 BHN MIN" / "550 MIN BHN".
// Spesifikasi kosong atau tidak terbaca: tetap tersimpan. Semua nilai dikosongkan: boleh (membatalkan isian yang salah).
// Nilai header berupa SmartHeaderNode: bungkusnya dibuka dengan plain().
def labels = ['Hardness 1', 'Hardness 2', 'Hardness 3']
def raw = [header.castinghardness1, header.castinghardness2, header.castinghardness3].collect { v ->
    def p = v == null ? null : plain(v)
    p == null ? '' : p.toString().trim()
}
if (raw.every { !it }) return true
if (!raw[0]) {
    showError("Hardness", "Hardness 1 is required when Hardness 2 or Hardness 3 is entered.")
    return false
}

def errors = []
def values = []
raw.eachWithIndex { s, i ->
    if (!s) return
    if (!(s ==~ /\d+(\.0+)?/) || new BigDecimal(s) <= 0) {
        errors << "${labels[i]}: '${s}' is not a positive whole number.".toString()
    } else {
        values << [labels[i], new BigDecimal(s)]
    }
}

def serialId = header.id == null ? null : plain(header.id)
if (serialId == null) {
    showError("Hardness", "Select an existing serial number.")
    return false
}
def rows = db.queryForList('''SELECT coalesce(nullif(btrim(sl.abmengineerhardness), ''), nullif(btrim(i.abmengineerhardness), '')) AS spec
  FROM tdproductiontag dt
  JOIN thproductiontag t ON t.id = dt.thproductiontagid
  LEFT JOIN tsproductionorder o ON o.id = t.tsproductionorderid
  LEFT JOIN tssalesline sl ON sl.id = o.tssaleslineid
  LEFT JOIN msitem i ON i.id = o.itemid
 WHERE dt.tsproductionserialid = ?''', Long.valueOf(serialId.toString()))
def spec = rows ? (rows[0].spec ?: '').toString().trim() : ''
def text = spec.toUpperCase().replace(',', '.')

BigDecimal lo = null
BigDecimal hi = null
def range = (text =~ /(\d+(?:\.\d+)?)\s*-\s*(\d+(?:\.\d+)?)/)
if (range.find()) {
    def a = new BigDecimal(range.group(1))
    def b = new BigDecimal(range.group(2))
    lo = a.min(b)
    hi = a.max(b)
} else {
    def mn = (text =~ /(\d+(?:\.\d+)?)[A-Z\s]*MIN/)
    if (mn.find()) lo = new BigDecimal(mn.group(1))
    def mx = (text =~ /(\d+(?:\.\d+)?)[A-Z\s]*MAX/)
    if (mx.find()) hi = new BigDecimal(mx.group(1))
}

values.each { pair ->
    def v = pair[1]
    if ((lo != null && v < lo) || (hi != null && v > hi)) {
        errors << "${pair[0]} = ${v.toBigInteger()} is out of specification (${spec}).".toString()
    }
}
if (errors) {
    showError("Hardness", errors.join("<br/>"))
    return false
}
return true
