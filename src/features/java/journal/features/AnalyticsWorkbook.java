package journal.features;

import journal.I18n;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;
import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDate;
import static java.nio.file.StandardCopyOption.*;

final class AnalyticsWorkbook {
    private final String language;
    private AnalyticsWorkbook(String language) { this.language=language; }
    private String text(String value) { return I18n.text(value,language); }

    static void save(Path target, AnalyticsData data, String language) throws IOException {
        Path output=target.toAbsolutePath();
        Path temporary=Files.createTempFile(output.getParent(),".journal-", ".xlsx");
        try {
            try(var stream=Files.newOutputStream(temporary); var book=new Workbook(stream,"School Journal","2.0")) {
                new AnalyticsWorkbook(language).write(book,data);
            }
            try { Files.move(temporary,output,ATOMIC_MOVE,REPLACE_EXISTING); }
            catch(AtomicMoveNotSupportedException e) { Files.move(temporary,output,REPLACE_EXISTING); }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private void write(Workbook book, AnalyticsData data) {
        Worksheet summary=sheet(book,"Сводка","Обзор успеваемости");
        band(summary,2,"Фильтры");
        summary.value(3,0,text("Класс"));
        String group=data.filters().group();
        summary.value(3,1,group==null?text("Все доступные"):group);
        filterDate(summary,4,"С",data.filters().from());
        filterDate(summary,5,"По",data.filters().to());
        band(summary,7,"Показатели");
        summary.value(8,0,text("Средний балл"));
        if(data.average()!=null) summary.value(8,1,data.average());
        summary.style(8,1).format("0.00").set();
        summary.value(9,0,text("Выставлено оценок"));
        summary.value(9,1,data.marks());
        summary.value(10,0,text("Посещаемость"));
        if(data.attendance()!=null) summary.value(10,1,data.attendance().movePointLeft(2));
        summary.style(10,1).format("0.0%").set();
        for(var plot:AnalyticsData.Plot.values()) details(book,data,plot);
    }

    private Worksheet sheet(Workbook book,String name,String title) {
        var ws=book.newWorksheet(text(name));
        ws.hideGridLines(); ws.width(0,45); ws.width(1,27); ws.rowHeight(0,33);
        ws.range(0,0,0,1).merge(); ws.value(0,0,text(title));
        ws.range(0,0,0,1).style().fillColor("1B6356").fontColor("FFFFFF").fontSize(16).bold().verticalAlignment("center").set();
        return ws;
    }
    private void band(Worksheet ws,int row,String label) {
        ws.value(row,0,text(label)); ws.rowHeight(row,22);
        ws.range(row,0,row,1).style().fillColor("DEEEE5").fontColor("18483D").bold().verticalAlignment("center").set();
    }
    private void filterDate(Worksheet ws,int row,String label,LocalDate date) {
        ws.value(row,0,text(label));
        if(date==null) ws.value(row,1,text("Без ограничения"));
        else { ws.value(row,1,date); ws.style(row,1).format("yyyy-mm-dd").set(); }
    }

    private void details(Workbook book,AnalyticsData data,AnalyticsData.Plot plot) {
        var ws=sheet(book,plot.sheet,plot.title);
        String key=text(plot.category), value=text(plot.measure);
        ws.value(2,0,key); ws.value(2,1,value); ws.rowHeight(2,24);
        var points=data.series().get(plot);
        int row=3;
        for(var point:points) {
            switch(plot) {
                case DAYS -> ws.value(row,0,LocalDate.parse(point.label()));
                case GRADES -> ws.value(row,0,Integer.valueOf(point.label()));
                default -> ws.value(row,0,point.label());
            }
            ws.value(row,1,point.value());
            row++;
        }
        int last=Math.max(3,row-1);
        if(plot==AnalyticsData.Plot.DAYS) ws.range(3,0,last,0).style().format("yyyy-mm-dd").set();
        ws.range(3,1,last,1).style().format(plot==AnalyticsData.Plot.GRADES?"#,##0":"0.00").set();
        String tableName="Journal_"+plot.name();
        var table=ws.range(2,0,last,1).createTable(key,value).setName(tableName).setDisplayName(tableName);
        table.styleInfo().setStyleName("TableStyleMedium4").setShowRowStripes(true);
        ws.range(2,0,2,1).style().fillColor("246D5C").fontColor("FFFFFF").bold().set();
        ws.freezePane(0,3);
        if(points.isEmpty()) ws.value(5,0,text("За период нет оценок"));
    }
}
