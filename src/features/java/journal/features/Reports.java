package journal.features;

import journal.*;
import static journal.Model.*;
import journal.Model.Menu;
import static journal.Ui.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.io.File;
import java.util.*;
import java.util.stream.Collectors;

public final class Reports implements Feature {
    private static final Map<String,String> LABELS=Map.ofEntries(
        Map.entry("den","Дата"),Map.entry("uchenik","Ученик"),Map.entry("uchenik_id","Код ученика"),
        Map.entry("klass","Класс"),Map.entry("predmet","Предмет"),Map.entry("tema","Тема урока"),
        Map.entry("ocenka","Оценка"),Map.entry("prisutstvie","Присутствие"),Map.entry("god","Учебный год"),
        Map.entry("godovaya","Годовая"),Map.entry("ekzamen","Экзамен"),Map.entry("itogovaya","Итоговая"),
        Map.entry("srednyaya","Средний балл"),Map.entry("kategoriya","Категория"));
    public void open(Desktop app,Menu m){
        app.run(null,()->{
            app.db.access(m.key(),"read");
            return new Filters(options(app,"SELECT DISTINCT uchenik_id AS id,uchenik AS label FROM journal.itogi ORDER BY label,id"),
                    options(app,"SELECT DISTINCT klass AS id,klass AS label FROM journal.uroki ORDER BY label"),
                    options(app,"SELECT DISTINCT god AS id,god::text AS label FROM journal.itogi ORDER BY id DESC"));
        },f->draw(app,m,f));
    }
    private record Filters(List<Option> students,List<Option> groups,List<Option> years){}
    private static List<Option> options(Desktop app,String q) throws Exception{
        return app.db.query(q).rows().stream().map(r->new Option(r.get("id"),r.get("label"),null)).toList();
    }
    private static ComboBox<Option> select(List<Option> options,boolean all){
        var b=new ComboBox<Option>();if(all)b.getItems().add(new Option("",I18n.text("Все"),null));b.getItems().addAll(options);b.getSelectionModel().selectFirst();return b;
    }
    private static String id(ComboBox<Option> b){return b.getValue()==null?"":b.getValue().id();}
    private static String quoted(String s){return "'"+s.replace("'","''")+"'";}
    private void draw(Desktop app,Menu m,Filters data){
        var student=select(data.students,false);var group=select(data.groups,false);var year=select(data.years,true);
        var start=new DatePicker();var end=new DatePicker();start.setEditable(false);end.setEditable(false);
        HBox filters=bar();
        switch(m.key()){
            case "certificate"->filters.getChildren().addAll(field("Ученик",student),field("Учебный год",year));
            case "class_sheet"->filters.getChildren().addAll(field("Класс",group),field("С",start),field("По",end));
            case "honors"->filters.getChildren().add(field("Учебный год",year));
        }
        var sql=new TextArea();sql.setId("report-sql");sql.setPrefRowCount(3);sql.setWrapText(true);
        var table=new TableView<Map<String,String>>();table.setId("report-result");
        table.setPlaceholder(label("Выполните запрос для просмотра результата","muted"));
        var execute=new Button(I18n.text("Выполнить"));execute.setId("run-query");execute.getStyleClass().add("primary");
        var export=new Button(I18n.text("Экспорт CSV"));export.setId("export-csv");export.getStyleClass().add("secondary");export.setDisable(true);
        Label error=label("","error"),count=label("","muted");Rows[] latest={null};
        Runnable invalidate=()->{latest[0]=null;export.setDisable(true);table.getItems().clear();count.setText("");error.setText("");};
        sql.textProperty().addListener((o,a,b)->invalidate.run());
        Runnable template=()->{
            var where=new ArrayList<String>();String fields,source,order;
            switch(m.key()){
                case "certificate"->{source="itogi";fields="uchenik, klass, god, predmet, godovaya, ekzamen, itogovaya";order="god DESC, predmet";where.add("uchenik_id = "+(id(student).isEmpty()?"0":id(student)));}
                case "honors"->{source="uspehi";fields="god, klass, uchenik, srednyaya, kategoriya";order="god DESC, klass, uchenik";}
                default->{source="uroki";fields="den, uchenik, klass, predmet, ocenka";order="den DESC, uchenik";}
            }
            if(!id(year).isEmpty())where.add("god = "+id(year));
            if(m.key().equals("class_sheet")){
                if(!id(group).isEmpty())where.add("klass = "+quoted(id(group)));
                if(start.getValue()!=null)where.add("den >= "+quoted(start.getValue().toString()));
                if(end.getValue()!=null)where.add("den <= "+quoted(end.getValue().toString()));
            }
            sql.setText("SELECT "+fields+"\nFROM journal."+source+(where.isEmpty()?"":"\nWHERE "+String.join(" AND ",where))+"\nORDER BY "+order+";");
        };
        for(var b:List.of(student,group,year))b.setOnAction(e->template.run());
        start.setOnAction(e->template.run());end.setOnAction(e->template.run());
        execute.setOnAction(e->{
            invalidate.run();String text=sql.getText();
            if(start.getValue()!=null && end.getValue()!=null && end.getValue().isBefore(start.getValue())){error.setText(I18n.text("Проверьте границы периода."));return;}
            app.run(execute,()->app.db.report(m.key(),text),result->{
                if(!text.equals(sql.getText()))return;
                latest[0]=result;table.getColumns().clear();
                for(String c:result.columns())table.getColumns().add(column(LABELS.getOrDefault(c,c),c.equals("uchenik")?220:125,row->row.get(c)));
                table.getItems().setAll(result.rows());count.setText(I18n.format("Строк: %s",result.rows().size()));export.setDisable(false);
                table.setPlaceholder(label("По этим условиям записей нет","muted"));
            },error::setText);
        });
        export.setOnAction(e->{File f=app.exportTarget(m.title(),"csv");if(f!=null)try{
            Rows r=latest[0];csv(f.toPath(),r,r.columns().stream().map(k->I18n.text(LABELS.getOrDefault(k,k))).toList());app.message(I18n.format("Сохранено: %s",f.getName()));
        }catch(Exception ex){error.setText(Model.error(ex));}});
        var help=new TitledPane(I18n.text("Поля и синтаксис SQL"),label("journal.uroki: den, uchenik_id, uchenik, klass, predmet, tema, ocenka, prisutstvie.\njournal.itogi: god, uchenik_id, uchenik, klass, predmet, godovaya, ekzamen, itogovaya.\njournal.uspehi: god, klass, uchenik_id, uchenik, srednyaya, kategoriya.\nSELECT, WHERE с AND, LIKE/ILIKE, ORDER BY и LIMIT от 1 до 5000.","muted"));
        help.setExpanded(false);
        var pane=box(10);if(!filters.getChildren().isEmpty())pane.getChildren().add(filters);
        pane.getChildren().addAll(field("Текст запроса",sql),help,bar(execute,export,spacer(),count),error,table);
        VBox.setVgrow(table,Priority.ALWAYS);app.show(m.title(),pane);template.run();if(!m.key().equals("sql"))execute.fire();
    }
}
