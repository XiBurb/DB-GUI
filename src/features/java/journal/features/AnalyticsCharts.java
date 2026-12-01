package journal.features;

import journal.I18n;
import javafx.collections.FXCollections;
import javafx.scene.chart.*;
import javafx.scene.control.Tooltip;
import javafx.util.StringConverter;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import static journal.features.AnalyticsData.*;

final class AnalyticsCharts {
    private AnalyticsCharts() {}

    static XYChart<?,?> create(Plot plot,List<Point> points) {
        XYChart<?,?> chart=switch(plot) {
            case DAYS -> trend(points);
            case STUDENTS -> ranking(points);
            case SUBJECTS,GRADES -> columns(plot,points);
        };
        boolean horizontal=plot==Plot.STUDENTS;
        chart.setHorizontalGridLinesVisible(!horizontal); chart.setVerticalGridLinesVisible(horizontal);
        chart.setHorizontalZeroLineVisible(false); chart.setVerticalZeroLineVisible(false);
        chart.setAlternativeColumnFillVisible(false); chart.setAlternativeRowFillVisible(false);
        chart.setAnimated(false); chart.setLegendVisible(false);
        chart.setId("plot-"+plot.ordinal()); chart.setAccessibleText(I18n.text(plot.title));
        chart.setMinHeight(153); chart.setPrefHeight(horizontal?193:160); chart.setMaxWidth(Double.MAX_VALUE);
        return chart;
    }

    private static NumberAxis numbers(double upper,double tick) {
        var axis=new NumberAxis(0,upper,tick);
        axis.setMinorTickVisible(false); axis.setTickMarkVisible(false); axis.setAnimated(false);
        return axis;
    }
    private static CategoryAxis categories() {
        var axis=new CategoryAxis(); axis.setAnimated(false); axis.setTickMarkVisible(false);
        axis.setGapStartAndEnd(true); return axis;
    }
    private static <X,Y> void add(XYChart.Series<X,Y> series,X x,Y y,Point point) {
        var datum=new XYChart.Data<X,Y>(x,y);
        datum.nodeProperty().addListener((observable,old,node)->{
            if(node==null) return;
            String value=point.value().toPlainString();
            if(I18n.language().equals("ru")) value=value.replace('.',',');
            Tooltip.install(node,new Tooltip(point.label()+" · "+value));
        });
        series.getData().add(datum);
    }

    private static BarChart<String,Number> columns(Plot plot,List<Point> points) {
        NumberAxis y;
        if(plot==Plot.GRADES) {
            double max=points.stream().mapToDouble(p->p.value().doubleValue()).max().orElse(0);
            double step=Math.max(1,Math.ceil(max/5));
            y=numbers(Math.max(step,Math.ceil(max/step)*step),step);
        } else y=numbers(5,1);
        var chart=new BarChart<String,Number>(categories(),y);
        chart.setAnimated(false); chart.setBarGap(0); chart.setCategoryGap(18);
        if(plot==Plot.GRADES) chart.getStyleClass().add("grade-distribution");
        var series=new XYChart.Series<String,Number>();
        for(Point point:points)
            add(series,point.label(),point.value(),point);
        chart.getData().add(series);
        return chart;
    }
    private static LineChart<Number,Number> trend(List<Point> points) {
        LocalDate first=LocalDate.parse(points.getFirst().label()),last=LocalDate.parse(points.getLast().label());
        long start=first.toEpochDay(),end=last.toEpochDay();
        double step=Math.max(1,Math.ceil((end-start)/6.0));
        var x=new NumberAxis(start,end==start?start+1:end,step);
        x.setForceZeroInRange(false); x.setMinorTickVisible(false); x.setTickMarkVisible(false); x.setAnimated(false);
        boolean years=first.getYear()!=last.getYear();
        String pattern=I18n.language().equals("ru")?(years?"dd.MM.yy":"dd.MM"):(years?"MMM d, yy":"MMM d");
        DateTimeFormatter fmt=DateTimeFormatter.ofPattern(pattern,Locale.getDefault());
        x.setTickLabelFormatter(new StringConverter<>() {
            public String toString(Number value){return LocalDate.ofEpochDay(value.longValue()).format(fmt);}
            public Number fromString(String value){throw new UnsupportedOperationException();}
        });
        var chart=new LineChart<Number,Number>(x,numbers(5,1));
        chart.setAnimated(false); chart.setCreateSymbols(true);
        var series=new XYChart.Series<Number,Number>();
        for(Point point:points) add(series,LocalDate.parse(point.label()).toEpochDay(),point.value(),point);
        chart.getData().add(series);
        return chart;
    }
    private static BarChart<Number,String> ranking(List<Point> points) {
        var captions=new ArrayList<String>(); var used=new HashSet<String>();
        for(Point point:points) {
            String full=point.label();
            String[] words=full.strip().split("\\s+");
            String shortName=String.join(" ",Arrays.copyOf(words,Math.min(2,words.length)));
            String name=shortName;
            if(!used.add(name)) {
                name=full;
                for(int i=2;!used.add(name);i++) name=full+" ("+i+")";
            }
            captions.add(name);
        }
        var y=categories(); y.setCategories(FXCollections.observableArrayList(captions.reversed()));
        y.setAutoRanging(false);
        var chart=new BarChart<Number,String>(numbers(5,1),y);
        chart.setAnimated(false); chart.setBarGap(0); chart.setCategoryGap(4);
        var series=new XYChart.Series<Number,String>();
        for(int i=0;i<points.size();i++) add(series,points.get(i).value(),captions.get(i),points.get(i));
        chart.getData().add(series);
        return chart;
    }
}
