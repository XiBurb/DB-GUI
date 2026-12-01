package journal;

import static journal.Model.*;
import journal.Model.Menu;
import static journal.Ui.*;
import javafx.collections.*;
import javafx.collections.transformation.*;
import javafx.geometry.*;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Supplier;

/** Общая форма предметных таблиц и справочников. */
public final class TablePane extends VBox {
    private final Desktop app; private final Menu menu; private final Table definition; private final RecordsDb repo;
    private final ObservableList<Map<String,String>> data=FXCollections.observableArrayList();
    private final TableView<Map<String,String>> table=new TableView<>();
    private final Label count=label("","muted"),error=label("","error");
    public TablePane(Desktop app,Menu menu){
        super(12);this.app=app;this.menu=menu;
        definition=app.db.tables.get(menu.key());repo=new RecordsDb(app.db,menu.key());
        TextField search=new TextField();search.setId("search");search.setPromptText(I18n.text("Поиск по всем столбцам"));search.setPrefWidth(260);
        var refresh=button("Обновить","refresh","secondary",this::refresh);
        var bar=bar(search,spacer(),refresh);
        if(menu.insert())bar.getChildren().add(button("Добавить","add","primary",()->edit(null)));
        if(menu.update()) {
            var b=button("Изменить","edit","secondary",()->edit(table.getSelectionModel().getSelectedItem()));
            b.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());bar.getChildren().add(b);
        }
        if(menu.delete()){
            var b=button("Удалить","delete","danger",this::delete);
            b.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());bar.getChildren().add(b);
        }
        bar.setMinHeight(42);table.setId("records");table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);table.setPlaceholder(label("Записей по выбранным условиям нет","muted"));
        for(Field f:definition.fields()){
            double width=switch(f.type()){case "ref","text"->170;case "date"->118;default->125;};
            TableColumn<Map<String,String>,String> col=Ui.column(f.title(),width,row->display(row,f));
            if(f.type().equals("date"))col.setMinWidth(96);
            if(f.key().equals("id_shkolnik"))col.setMinWidth(145);
            table.getColumns().add(col);
        }
        var filtered=new FilteredList<>(data);var sorted=new SortedList<>(filtered);sorted.comparatorProperty().bind(table.comparatorProperty());table.setItems(sorted);
        search.textProperty().addListener((o,a,v)->{
            String q=v.strip().toLowerCase(Locale.ROOT);
            filtered.setPredicate(row->definition.fields().stream().anyMatch(f->display(row,f).toLowerCase(Locale.ROOT).contains(q)));});
        filtered.addListener((javafx.collections.ListChangeListener<Map<String,String>>)x->count.setText(I18n.format("Записей: %s",filtered.size())));
        table.setOnMouseClicked(e->{if(e.getClickCount()==2 && menu.update() && table.getSelectionModel().getSelectedItem()!=null)edit(table.getSelectionModel().getSelectedItem());});
        getChildren().addAll(bar,table,bar(count,spacer(),error));VBox.setVgrow(table,Priority.ALWAYS);refresh();
    }
    private void refresh(){app.run(null,repo::list,response->{data.setAll(response.rows());error.setText("");count.setText(I18n.format("Записей: %s",table.getItems().size()));},error::setText);}
    private void edit(Map<String,String> row){
        app.run(this,()->repo.options(row==null?"create":"update"),opts->form(row,opts),error::setText);
    }
    private void form(Map<String,String> row,Map<String,List<Option>> options){
        var body=box(14);body.getStyleClass().add("workspace");var grid=grid();columns(grid,2);
        var values=new LinkedHashMap<String,Supplier<String>>();var refs=new HashMap<String,ComboBox<Option>>();
        int index=0;
        for(Field f:definition.fields()){
            if(f.computed())continue;
            String value=row==null?initial(f):row.get(f.key());Control control;
            switch(f.type()){
                case "ref"->{
                    var b=new ComboBox<Option>();b.getItems().setAll(options.getOrDefault(f.key(),List.of()));
                    if(f.optional())b.getItems().addFirst(new Option("","—",null));
                    b.getItems().stream().filter(o->o.id().equals(value)).findFirst().ifPresent(b::setValue);
                    if(row==null && b.getValue()==null)b.getSelectionModel().selectFirst();
                    refs.put(f.key(),b);values.put(f.key(),()->b.getValue()==null?null:b.getValue().id());control=b;
                }
                case "choice"->{
                    var b=new ComboBox<String>();if(f.optional())b.getItems().add("");b.getItems().addAll(f.values());
                    b.setConverter(new javafx.util.StringConverter<>() {
                        public String toString(String item){return item==null?"":I18n.text(item);}
                        public String fromString(String item){return item;}
                    });b.setValue(value);
                    values.put(f.key(),b::getValue);control=b;
                }
                case "date"->{
                    var d=new DatePicker();if(value!=null&&!value.isBlank())d.setValue(LocalDate.parse(value));
                    d.setEditable(false);values.put(f.key(),()->d.getValue()==null?null:d.getValue().toString());control=d;
                }
                default->{
                    var t=new TextField(Objects.toString(value,""));values.put(f.key(),t::getText);control=t;
                }
            }
            control.setId("field-"+f.key());grid.add(field(f.title(),control),index%2,index/2);index++;
        }
        if(row==null && refs.containsKey("id_shkolnik") && refs.containsKey("id_klass")){
            ComboBox<Option> student=refs.get("id_shkolnik"),group=refs.get("id_klass");
            Runnable sync=()->{if(student.getValue()!=null)group.getItems().stream().filter(o->o.id().equals(student.getValue().group())).findFirst().ifPresent(group::setValue);};
            student.valueProperty().addListener((o,a,b)->sync.run());sync.run();
        }
        var bad=label("","error");bad.setId("form-error");
        var save=new Button(I18n.text("Сохранить"));save.setId("save-grade");save.getStyleClass().addAll("primary","save-grade");save.setDefaultButton(true);
        var title=row==null?"Новая запись":"Изменение записи";
        var view=scroll(grid);VBox.setVgrow(view,Priority.ALWAYS);body.getChildren().addAll(label(title,"section-title"),view,bad);
        var win=app.window(title,body,getScene().getWindow(),685,Math.min(610,270+index/2*73));
        var cancel=button("Отмена","cancel","secondary",win::close);cancel.setCancelButton(true);body.getChildren().add(bar(spacer(),cancel,save));
        save.setOnAction(e->{
            var fields=new HashMap<String,String>();values.forEach((k,v)->fields.put(k,v.get()));
            app.run(save,()->repo.save(row==null?"create":"update",row,fields),id->{win.close();refresh();app.message("Запись сохранена");},bad::setText);
        });
        win.show();
    }
    private static String initial(Field f){
        if(f.initial()==null)return null;
        return switch(f.initial()){case "today"->LocalDate.now().toString();case "year"->Integer.toString(LocalDate.now().getYear());default->f.initial();};
    }
    private void delete(){
        var row=table.getSelectionModel().getSelectedItem();if(row==null)return;
        String summary=String.join(" · ",definition.fields().stream().limit(3).map(f->display(row,f)).toList());
        var cancel=new ButtonType(I18n.text("Отмена"),ButtonBar.ButtonData.CANCEL_CLOSE);
        var confirm=new Alert(Alert.AlertType.CONFIRMATION,I18n.format("Удалить запись «%s»?",summary),cancel,ButtonType.OK);
        confirm.initOwner(getScene().getWindow());confirm.setTitle(I18n.text("Удаление записи"));confirm.setHeaderText(I18n.text(menu.title()));
        confirm.showAndWait().filter(ButtonType.OK::equals).ifPresent(b->app.run(this,()->repo.save("delete",row,Map.of()),id->{refresh();app.message("Запись удалена");},error::setText));
    }
}
