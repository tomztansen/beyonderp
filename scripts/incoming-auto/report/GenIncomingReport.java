import java.awt.Color;
import java.nio.file.*;
import net.sf.jasperreports.crosstabs.design.*;
import net.sf.jasperreports.crosstabs.type.CrosstabTotalPositionEnum;
import net.sf.jasperreports.engine.*;
import net.sf.jasperreports.engine.design.*;
import net.sf.jasperreports.engine.type.*;
import net.sf.jasperreports.engine.xml.JRXmlWriter;

/**
 * Membangun template RPT_INCOMING_MONTHLY (pivot Incoming per bulan, crosstab) lewat API JasperReports 7
 * lalu menulisnya ke JRXML. Argumen: [0] file query SQL, [1] file .jrxml keluaran.
 */
public class GenIncomingReport {
    static final String FONT = "Arial";
    static final Color HEAD = new Color(0xF4, 0xB0, 0x84);   // oranye muda (judul kolom/baris)
    static final Color SUB = new Color(0xFC, 0xE4, 0xD6);    // subtotal
    static final Color TOT = new Color(0xF8, 0xCB, 0xAD);    // total

    public static void main(String[] a) throws Exception {
        String query = new String(Files.readAllBytes(Paths.get(a[0])), "UTF-8");
        JasperDesign d = new JasperDesign();
        d.setName("RPT_INCOMING_MONTHLY");
        d.setPageWidth(842); d.setPageHeight(595); d.setOrientation(OrientationEnum.LANDSCAPE);
        d.setColumnWidth(802); d.setLeftMargin(20); d.setRightMargin(20); d.setTopMargin(20); d.setBottomMargin(20);
        d.setWhenNoDataType(WhenNoDataTypeEnum.ALL_SECTIONS_NO_DETAIL);

        // multi-select (CHOSENBOX): daftar nilai; null/kosong = semua ($X{IN} menjadi 0 = 0)
        param(d, "p_status", "java.util.Collection");
        param(d, "p_category", "java.util.Collection");
        param(d, "p_from_date", "java.time.LocalDate");
        param(d, "p_to_date", "java.time.LocalDate");
        // tanggal opsional: null LocalDate tidak bisa di-bind JDBC, jadi dipakai teks turunan ('' = tidak difilter)
        derived(d, "p_from_key", "$P{p_from_date} == null ? \"\" : $P{p_from_date}.toString()");
        derived(d, "p_to_key", "$P{p_to_date} == null ? \"\" : $P{p_to_date}.toString()");

        JRDesignQuery q = new JRDesignQuery();
        q.setLanguage("sql");
        q.setText(query);
        d.setQuery(q);

        field(d, "status", "java.lang.String");
        field(d, "itemcode", "java.lang.String");
        field(d, "description", "java.lang.String");
        field(d, "uom", "java.lang.String");
        field(d, "procurement_category", "java.lang.String");
        field(d, "month_key", "java.lang.String");
        field(d, "qty", "java.math.BigDecimal");

        // ---- judul + keterangan filter
        JRDesignBand title = new JRDesignBand();
        title.setHeight(66);
        title.addElement(plain(text("\"INCOMING - QTY PER MONTH BY STATUS\"", 0, 0, 802, 20, 13f, true, HorizontalTextAlignEnum.LEFT, null)));
        title.addElement(plain(text("\"Status : \" + ($P{p_status} == null || $P{p_status}.isEmpty() ? \"All (Outstanding + Shipped + Arrived)\" : String.join(\", \", $P{p_status}))"
                + " + \"     Month : \" + ($P{p_from_date} == null && $P{p_to_date} == null ? \"All\" : "
                + "(($P{p_from_date} == null ? \"...\" : $P{p_from_date}.format(java.time.format.DateTimeFormatter.ofPattern(\"dd/MM/yyyy\"))) + \" to \" + "
                + "($P{p_to_date} == null ? \"...\" : $P{p_to_date}.format(java.time.format.DateTimeFormatter.ofPattern(\"dd/MM/yyyy\")))))",
                0, 22, 802, 14, 8f, false, HorizontalTextAlignEnum.LEFT, null)));
        title.addElement(plain(text("\"Outstanding = Arrival Plan (detail); Shipped & Arrived = Arrival Date & Qty of the Incoming row. (blank) = no Arrival Date\"",
                0, 36, 802, 14, 8f, false, HorizontalTextAlignEnum.LEFT, null)));
        // daftar kategori bisa panjang: tinggi baris ikut melar, bukan font mengecil
        JRDesignTextField cat = plain(text("\"Procurement Category : \" + ($P{p_category} == null || $P{p_category}.isEmpty() ? \"All\" : String.join(\", \", $P{p_category}))",
                0, 50, 802, 14, 8f, false, HorizontalTextAlignEnum.LEFT, null));
        cat.setTextAdjust(TextAdjustEnum.STRETCH_HEIGHT);
        cat.setVerticalTextAlign(VerticalTextAlignEnum.TOP);
        title.addElement(cat);
        d.setTitle(title);

        // ---- crosstab di summary
        JRDesignBand summary = new JRDesignBand();
        summary.setHeight(70);
        summary.addElement(crosstab());
        d.setSummary(summary);

        // ---- footer halaman
        JRDesignBand footer = new JRDesignBand();
        footer.setHeight(16);
        footer.addElement(plain(text("\"Printed : \" + new java.text.SimpleDateFormat(\"dd/MM/yyyy HH:mm\").format(new java.util.Date())", 0, 2, 400, 12, 7f, false, HorizontalTextAlignEnum.LEFT, null)));
        footer.addElement(plain(text("\"Page \" + $V{PAGE_NUMBER}", 700, 2, 102, 12, 7f, false, HorizontalTextAlignEnum.RIGHT, null)));
        d.setPageFooter(footer);

        JRXmlWriter.writeReport(d, a[1], "UTF-8");
        System.out.println("OK " + a[1]);
    }

    static JRDesignCrosstab crosstab() throws JRException {
        JRDesignCrosstab c = new JRDesignCrosstab();
        c.setX(0); c.setY(0); c.setWidth(802); c.setHeight(70);
        c.setRepeatColumnHeaders(true);
        c.setRepeatRowHeaders(true);

        // baris: UOM (total per UOM, tanpa grand total lintas satuan) > Item Code (subtotal) > Description
        // total sebuah grup crosstab = jumlah SELURUH grup itu di dalam induknya:
        //   total grup description = subtotal per item; total grup itemcode = total per UOM; grup uom tanpa total (MT & pcs tidak dijumlah)
        c.addRowGroup(rowGroup("uom", "$F{uom}", 34, CrosstabTotalPositionEnum.NONE, null, 0, null));
        c.addRowGroup(rowGroup("itemcode", "$F{itemcode}", 70, CrosstabTotalPositionEnum.END, "\"Total \" + $V{uom}", 290, TOT));
        c.addRowGroup(rowGroup("description", "$F{description}", 220, CrosstabTotalPositionEnum.END, "\"Total \" + $V{itemcode}", 220, SUB));

        // kolom: bulan (kunci YYYY-MM, '9999-99' = Arrival Date kosong) + Grand Total
        JRDesignCrosstabColumnGroup col = new JRDesignCrosstabColumnGroup();
        col.setName("month");
        col.setHeight(18);
        col.setTotalPosition(CrosstabTotalPositionEnum.END);
        col.setBucket(bucket("$F{month_key}"));
        col.setHeader(cell(text("\"9999-99\".equals($V{month}) ? \"(blank)\" : $V{month}.substring(2)", 0, 0, 52, 18, 8f, true, HorizontalTextAlignEnum.CENTER, HEAD), HEAD));
        col.setTotalHeader(cell(text("\"Grand Total\"", 0, 0, 60, 18, 8f, true, HorizontalTextAlignEnum.CENTER, TOT), TOT));
        c.addColumnGroup(col);

        JRDesignCrosstabMeasure m = new JRDesignCrosstabMeasure();
        m.setName("qtySum");
        m.setValueClassName("java.math.BigDecimal");
        m.setValueExpression(new JRDesignExpression("$F{qty}"));
        m.setCalculation(CalculationEnum.SUM);
        c.addMeasure(m);

        // sel isi: detail, subtotal item, total UOM, masing-masing x (bulan | grand total)
        c.addCell(valueCell(null, null, 52, null, false));
        c.addCell(valueCell(null, "month", 60, TOT, true));
        c.addCell(valueCell("description", null, 52, SUB, true));
        c.addCell(valueCell("description", "month", 60, SUB, true));
        c.addCell(valueCell("itemcode", null, 52, TOT, true));
        c.addCell(valueCell("itemcode", "month", 60, TOT, true));

        // sudut kiri atas
        JRDesignCellContents corner = new JRDesignCellContents();
        corner.setBackcolor(HEAD); corner.setMode(ModeEnum.OPAQUE);
        corner.addElement(text("\"UOM\"", 0, 0, 34, 18, 8f, true, HorizontalTextAlignEnum.CENTER, HEAD));
        corner.addElement(text("\"Item Code\"", 34, 0, 70, 18, 8f, true, HorizontalTextAlignEnum.CENTER, HEAD));
        corner.addElement(text("\"Description\"", 104, 0, 220, 18, 8f, true, HorizontalTextAlignEnum.CENTER, HEAD));
        c.setHeaderCell(corner);
        return c;
    }

    static JRDesignCrosstabRowGroup rowGroup(String name, String expr, int width, CrosstabTotalPositionEnum total, String totalLabel, int totalWidth, Color totalBg) {
        JRDesignCrosstabRowGroup g = new JRDesignCrosstabRowGroup();
        g.setName(name);
        g.setWidth(width);
        g.setTotalPosition(total);
        g.setBucket(bucket(expr));
        g.setHeader(cell(text("$V{" + name + "}", 0, 0, width, 16, 8f, !"description".equals(name), HorizontalTextAlignEnum.LEFT, null), null));
        if (totalLabel != null) {
            g.setTotalHeader(cell(text(totalLabel, 0, 0, totalWidth, 16, 8f, true, HorizontalTextAlignEnum.LEFT, totalBg), totalBg));
        }
        return g;
    }

    static JRDesignCrosstabBucket bucket(String expr) {
        JRDesignCrosstabBucket b = new JRDesignCrosstabBucket();
        b.setValueClassName("java.lang.String");
        b.setExpression(new JRDesignExpression(expr));
        return b;
    }

    static JRDesignCrosstabCell valueCell(String rowTotal, String colTotal, int width, Color bg, boolean bold) {
        JRDesignCrosstabCell cell = new JRDesignCrosstabCell();
        cell.setWidth(width);
        cell.setHeight(16);
        cell.setRowTotalGroup(rowTotal);
        cell.setColumnTotalGroup(colTotal);
        JRDesignTextField t = text("$V{qtySum} == null || $V{qtySum}.signum() == 0 ? null : $V{qtySum}", 0, 0, width, 16, 8f, bold, HorizontalTextAlignEnum.RIGHT, bg);
        t.setPattern("#,##0.00");
        cell.setContents(cell(t, bg));
        return cell;
    }

    static JRDesignCellContents cell(JRDesignElement e, Color bg) {
        JRDesignCellContents cc = new JRDesignCellContents();
        if (bg != null) { cc.setBackcolor(bg); cc.setMode(ModeEnum.OPAQUE); }
        // garis di SEL (ikut setinggi grup: kotak UOM/Item Code membentang ke bawah), bukan di teks
        cc.getLineBox().getPen().setLineWidth(0.5f);
        cc.getLineBox().getPen().setLineColor(new Color(0xBF, 0xBF, 0xBF));
        if (e instanceof JRDesignTextField t) t.getLineBox().getPen().setLineWidth(0f);
        cc.addElement(e);
        return cc;
    }

    static JRDesignTextField text(String expr, int x, int y, int w, int h, float size, boolean bold, HorizontalTextAlignEnum align, Color bg) {
        JRDesignTextField t = new JRDesignTextField();
        t.setX(x); t.setY(y); t.setWidth(w); t.setHeight(h);
        t.setExpression(new JRDesignExpression(expr));
        t.setFontName(FONT); t.setFontSize(size); t.setBold(bold);
        t.setHorizontalTextAlign(align);
        t.setVerticalTextAlign(VerticalTextAlignEnum.MIDDLE);
        t.setBlankWhenNull(true);
        t.setTextAdjust(TextAdjustEnum.SCALE_FONT);
        if (bg != null) { t.setBackcolor(bg); t.setMode(ModeEnum.OPAQUE); }
        t.getLineBox().getPen().setLineWidth(0.5f);
        t.getLineBox().getPen().setLineColor(new Color(0xBF, 0xBF, 0xBF));
        t.getLineBox().setLeftPadding(2); t.getLineBox().setRightPadding(2);
        return t;
    }

    static JRDesignTextField plain(JRDesignTextField t) {
        t.getLineBox().getPen().setLineWidth(0f);
        t.getLineBox().setLeftPadding(0);
        return t;
    }

    static void param(JasperDesign d, String name, String cls) throws JRException {
        JRDesignParameter p = new JRDesignParameter();
        p.setName(name); p.setValueClassName(cls);
        d.addParameter(p);
    }

    static void derived(JasperDesign d, String name, String expr) throws JRException {
        JRDesignParameter p = new JRDesignParameter();
        p.setName(name); p.setValueClassName("java.lang.String"); p.setForPrompting(false);
        p.setDefaultValueExpression(new JRDesignExpression(expr));
        d.addParameter(p);
    }

    static void field(JasperDesign d, String name, String cls) throws JRException {
        JRDesignField f = new JRDesignField();
        f.setName(name); f.setValueClassName(cls);
        d.addField(f);
    }
}
