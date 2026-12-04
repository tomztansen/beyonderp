// Uji logika script GEN_TAG_EXEC dengan SmartHeaderNode ASLI dan fungsi GMS tiruan (tidak menyentuh database).
import com.vaadinerp.service.ScriptExecutorService.SmartHeaderNode as N
import groovy.json.JsonOutput

def scriptFile = new File(args[0])
int fail = 0

def runCase = { String name, Map hv, Closure check ->
    def header = [:]
    hv.each { k, v -> header[k] = new N(v) }
    def log = []
    def binding = new Binding([
        header         : header,
        JsonOutput     : JsonOutput,
        showError      : { t, m -> log << ('ERROR|' + m) },
        showSuccess    : { t, m -> log << ('OK|' + m) },
        clearForm      : { -> log << 'clearForm' },
        showYesNoDialog: { t, m, Closure c -> log << 'DIALOG'; c.call() },
        executeProcedure: { Object... a -> log << ('PROC|' + a[0] + '|' + a[2]); a[1].call(true) }
    ])
    try { new GroovyShell(binding).evaluate(scriptFile) } catch (Throwable e) { log << ('EXCEPTION|' + e) }
    def proc = log.find { it.startsWith('PROC|') }
    def json = proc ? new groovy.json.JsonSlurper().parseText(proc.split('\\|', 3)[2]) : null
    boolean ok = check(log, json)
    if (!ok) fail++
    println((ok ? '  OK    ' : '  GAGAL ') + name + '\n          ' + log)
}

def base = { Map o = [:] ->
    [tsproductionorderid: 182L, quantity: 3, quantityperbox: 10, reminderqty: 100,
     isunique: true, overmake: false, note: '  halo  '] + o
}

runCase('1. sisa cukup (100 > 3x10): semua tag penuh, note dipotong', base(), { l, j ->
    j && j.orderId == 182 && j.isUnique == true && j.qtyPerBox == 10 && j.totalBoxes == 3 && j.qtyOrdered == null && j.note == 'halo' && l.contains('clearForm') })
runCase('2. sisa kecil (25 <= 3x10): tag terakhir diisi sisa', base([reminderqty: 25]), { l, j ->
    j && j.qtyOrdered == 25 && j.totalBoxes == 3 && j.note == 'halo' })
runCase('3. sisa sama persis (30 = 3x10): jalur sisa, hasil tetap 3 tag penuh', base([reminderqty: 30]), { l, j ->
    j && j.qtyOrdered == 30 })
runCase('4. Overmake: tanpa pengecekan sisa, semua tag penuh', base([overmake: true, reminderqty: 0]), { l, j ->
    j && j.qtyOrdered == null && j.totalBoxes == 3 })
runCase('5. batch (isunique false)', base([isunique: false]), { l, j -> j && j.isUnique == false })
runCase('6. tanpa note (null) -> note null', base([note: null]), { l, j -> j && j.note == null })
runCase('7. note spasi saja -> note null', base([note: '    ']), { l, j -> j && j.note == null })
runCase('8. note "true" tetap teks', base([note: 'true']), { l, j -> j && j.note == 'true' })
runCase('9. 500 tag boleh', base([quantity: 500, reminderqty: 99999]), { l, j -> j && j.totalBoxes == 500 })
runCase('10. 501 tag ditolak', base([quantity: 501]), { l, j -> j == null && l.any { it.contains('Maximum 500 tags') } && !l.contains('DIALOG') })
runCase('11. note 1001 karakter ditolak', base([note: 'x' * 1001]), { l, j -> j == null && l.any { it.contains('Note is too long') } })
runCase('12. note 1000 karakter boleh', base([note: 'x' * 1000]), { l, j -> j && j.note.length() == 1000 })
runCase('13. sisa <= 0 tanpa Overmake ditolak', base([reminderqty: 0]), { l, j -> j == null && l.any { it.contains('Overmake') } })
runCase('14. quantity 0 ditolak', base([quantity: 0]), { l, j -> j == null && l.any { it.contains('Empty Production Id') } })
runCase('15. order id berupa teks', base([tsproductionorderid: '182']), { l, j -> j && j.orderId == 182 })
runCase('16. isi per box kosong -> null di JSON (prosedur menjadikannya 1)', base([quantityperbox: null, reminderqty: 5]), { l, j -> j && j.qtyPerBox == null })
def tanpaNote = base()
tanpaNote.remove('note')
runCase('17. field note tidak ada di form sama sekali', tanpaNote, { l, j -> j && j.note == null })

println(fail == 0 ? '\nSEMUA UJI LULUS' : '\nGAGAL: ' + fail)
System.exit(fail == 0 ? 0 : 1)
