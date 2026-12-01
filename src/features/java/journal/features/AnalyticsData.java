package journal.features;

import journal.Db;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** One role-scoped PostgreSQL snapshot feeds both the charts and the Excel tables. */
record AnalyticsData(Filters filters, List<String> classes, long marks, BigDecimal average,
                     BigDecimal attendance, Map<Plot,List<Point>> series) {
    record Filters(LocalDate from, LocalDate to, String group) {}
    record Point(String label, BigDecimal value) {}

    enum Plot {
        SUBJECTS("Средний балл по предметам","По предметам","Предмет","Средний балл",
                "predmet AS label, round(avg(ocenka),2) AS value",
                " GROUP BY predmet HAVING count(ocenka)>0 ORDER BY value DESC, label"),
        DAYS("Средний балл по дням","По дням","Дата","Средний балл",
                "den AS label, round(avg(ocenka),2) AS value",
                " GROUP BY den HAVING count(ocenka)>0 ORDER BY den"),
        GRADES("Распределение оценок","Оценки","Оценка","Количество оценок",
                "ocenka AS label, count(*) AS value",
                " AND ocenka IS NOT NULL GROUP BY ocenka ORDER BY ocenka"),
        STUDENTS("Первые 10 учеников по среднему баллу","Ученики","Ученик","Средний балл",
                "uchenik AS label, round(avg(ocenka),2) AS value",
                " GROUP BY uchenik_id, uchenik HAVING count(ocenka)>0 ORDER BY value DESC, label, uchenik_id LIMIT 10");

        final String title, sheet, category, measure, select, grouping;
        Plot(String title,String sheet,String category,String measure,String select,String grouping) {
            this.title=title; this.sheet=sheet; this.category=category; this.measure=measure;
            this.select=select; this.grouping=grouping;
        }
    }

    private static final String FILTERED = """
             FROM journal.uroki
             WHERE (?::date IS NULL OR den >= ?::date) AND (?::date IS NULL OR den <= ?::date)
               AND (?::text IS NULL OR klass = ?)
            """;

    static AnalyticsData load(Db db, Filters filters) throws Exception {
        if(filters.from()!=null && filters.to()!=null && filters.from().isAfter(filters.to()))
            throw new IllegalArgumentException("Дата начала должна быть раньше даты окончания.");
        return db.readSnapshot("dashboard",()->read(db,filters));
    }

    private static AnalyticsData read(Db db, Filters filters) throws Exception {
        String from=Objects.toString(filters.from(),null), to=Objects.toString(filters.to(),null);
        String[] args={from,from,to,to,filters.group(),filters.group()};
        var classes=db.query("SELECT DISTINCT klass FROM journal.uroki ORDER BY klass")
                .rows().stream().map(r->r.get("klass")).toList();
        var totals=db.query("""
                SELECT count(ocenka) AS marks, round(avg(ocenka),2) AS average,
                       round(100.0 * count(*) FILTER (WHERE prisutstvie='да') / nullif(count(*),0),1) AS attendance
                """+FILTERED,args).rows().getFirst();
        var series=new EnumMap<Plot,List<Point>>(Plot.class);
        for(Plot plot:Plot.values()) {
            var rows=db.query("SELECT "+plot.select+FILTERED+plot.grouping,args).rows();
            var points=rows.stream().map(r->new Point(r.get("label"),new BigDecimal(r.get("value")))).toList();
            series.put(plot,plot==Plot.GRADES ? allGrades(points) : points);
        }
        return new AnalyticsData(filters,classes,Long.parseLong(totals.get("marks")),
                decimal(totals.get("average")),decimal(totals.get("attendance")),Map.copyOf(series));
    }

    private static BigDecimal decimal(String value) { return value==null?null:new BigDecimal(value); }

    private static List<Point> allGrades(List<Point> points) {
        var counts=new HashMap<String,BigDecimal>();
        for(Point point:points) counts.put(point.label(),point.value());
        return List.of("2","3","4","5").stream()
                .map(grade->new Point(grade,counts.getOrDefault(grade,BigDecimal.ZERO))).toList();
    }
}
