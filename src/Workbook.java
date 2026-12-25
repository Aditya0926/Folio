import java.io.*;
import java.util.zip.*;
import java.net.URLDecoder;
import static java.nio.charset.StandardCharsets.UTF_8;

/** A minimal OOXML writer. Vendor input is always a string, never a spreadsheet formula. */
final class Workbook {
    static final String SHEET="http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    static final String REL="http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    static final String[] HEADER={"Vendor","Invoice number","Invoice date","Currency","GSTIN","Subtotal","Tax","Total","Source file"};
    static String esc(String s){
        return s.replaceAll("[\\p{Cntrl}\\uFFFE\\uFFFF]"," ").replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
    }
    static void entry(ZipOutputStream z, String name, String body) throws IOException {
        z.putNextEntry(new ZipEntry(name));z.write(body.getBytes(UTF_8));z.closeEntry();
    }
    static void row(StringBuilder xml,String[] vals,int n){
        if(vals.length!=HEADER.length)throw new IllegalArgumentException();
        xml.append("<row r=\"").append(n).append("\">");
        for(int i=0;i<vals.length;i++){
            String v=n==1?vals[i]:URLDecoder.decode(vals[i],UTF_8);
            if(v.length()>512)throw new IllegalArgumentException();
            xml.append("<c r=\"").append((char)('A'+i)).append(n);
            if(i>=5 && i<=7 && n>1 && !v.isEmpty()){
                if(!v.matches("[0-9]{1,12}(?:\\.[0-9]{1,2})?"))throw new IllegalArgumentException();
                xml.append("\" s=\"2\"><v>").append(v).append("</v></c>");
            } else xml.append("\" t=\"inlineStr\" s=\"").append(n==1?1:0).append("\"><is><t>").append(esc(v)).append("</t></is></c>");
        }
        xml.append("</row>");
    }
    static byte[] write(String data) throws IOException {
        String[] lines=data.split("\n",-1);
        if(lines.length>5000)throw new IllegalArgumentException();
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(var z=new ZipOutputStream(bytes)){
            entry(z,"[Content_Types].xml","""
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
            <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
            <Default Extension="xml" ContentType="application/xml"/>
            <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
            <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
            <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
            </Types>""");
            String rs="<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">";
            String end="</Relationships>";
            entry(z,"_rels/.rels",rs+"<Relationship Id=\"rId1\" Type=\""+REL+"/officeDocument\" Target=\"xl/workbook.xml\"/>"+end);
            entry(z,"xl/workbook.xml","<workbook xmlns=\""+SHEET+"\" xmlns:r=\""+REL+"\"><sheets><sheet name=\"Invoices\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
            entry(z,"xl/_rels/workbook.xml.rels",rs+"<Relationship Id=\"rId1\" Type=\""+REL+"/worksheet\" Target=\"worksheets/sheet1.xml\"/><Relationship Id=\"rId2\" Type=\""+REL+"/styles\" Target=\"styles.xml\"/>"+end);
            entry(z,"xl/styles.xml","""
            <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
            <fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><color rgb="FFFFFFFF"/><sz val="11"/><name val="Calibri"/></font></fonts>
            <fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF23493F"/><bgColor indexed="64"/></patternFill></fill></fills>
            <borders count="1"><border/></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
            <cellXfs count="3"><xf xfId="0" numFmtId="0" fontId="0" fillId="0" borderId="0"/><xf xfId="0" numFmtId="0" fontId="1" fillId="2" borderId="0" applyFill="1" applyFont="1"/><xf xfId="0" numFmtId="4" fontId="0" fillId="0" borderId="0" applyNumberFormat="1"/></cellXfs>
            <cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>""");
            var sheet=new StringBuilder("<worksheet xmlns=\""+SHEET+"\"><sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews><cols>");
            int[] widths={33,23,18,14,23,18,18,18,42};
            for(int i=1;i<=9;i++)sheet.append("<col min=\""+i+"\" max=\""+i+"\" width=\""+widths[i-1]+"\" customWidth=\"1\"/>");
            sheet.append("</cols><sheetData>");row(sheet,HEADER,1);
            for(int i=0;i<lines.length;i++)row(sheet,lines[i].split("\t",-1),i+2);
            sheet.append("</sheetData><autoFilter ref=\"A1:I"+(lines.length+1)+"\"/></worksheet>");
            entry(z,"xl/worksheets/sheet1.xml",sheet.toString());
        }
        return bytes.toByteArray();
    }
}
