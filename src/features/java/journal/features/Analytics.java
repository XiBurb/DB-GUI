package journal.features;

import journal.*;
import journal.Model.Menu;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.io.File;
import java.math.BigDecimal;
import java.util.*;
import static journal.Ui.*;
import static journal.features.AnalyticsData.*;

public final class Analytics implements Feature {
    public void open(Desktop app,Menu item) { new Page(app).open(item); }

    private static final class Page {
        private final Desktop app;
        private final DatePicker from=new DatePicker(),to=new DatePicker();
        private final ComboBox<String> group=new ComboBox<>();
        private final String all=I18n.text("Все доступные");
        private final Button apply,export;
        private final Label feedback=label("","muted");
        private final GridPane metrics=new GridPane(),plots=new GridPane();
        private final List<Node> cards=new ArrayList<>();
        private final List<Button> pngButtons=new ArrayList<>();
        private final FlowPane filters=new FlowPane(10,8);
        private AnalyticsData shown;
        private boolean loading,saving;
        private int plotColumns;

        Page(Desktop app) {
            this.app=app;
            apply=button("Применить","chart-apply","primary",this::load);
            export=button("Экспорт XLSX","export-xlsx","secondary",this::saveExcel);
        }

        void open(Menu item) {
            from.setId("chart-from"); to.setId("chart-to"); group.setId("chart-class");
            for(DatePicker date:List.of(from,to)) {
                date.setEditable(false); date.setPrefWidth(145); date.setPromptText(I18n.text("дд.мм.гггг"));
            }
            group.setPrefWidth(178); group.getItems().add(all); group.setValue(all);
            var reset=button("Сбросить","chart-reset","secondary",()->{
                from.setValue(null); to.setValue(null); group.setValue(all); load();
            });
            filters.getStyleClass().addAll("panel","analytics-filters"); filters.setRowValignment(VPos.BOTTOM);
            filters.getChildren().addAll(field("С",from),field("По",to),field("Класс",group),apply,reset,export);
            feedback.setId("analytics-feedback"); feedback.managedProperty().bind(feedback.textProperty().isNotEmpty());
            metrics.setHgap(12); columns(metrics,3); plots.setHgap(14); plots.setVgap(14);
            var page=box(10,filters,feedback,metrics,plots); page.getStyleClass().add("analytics-page");
            var scroll=scroll(page); scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            scroll.viewportBoundsProperty().addListener((o,a,b)->arrange(b.getWidth()<735?1:2));
            arrange(2);
            from.valueProperty().addListener((o,a,b)->edited()); to.valueProperty().addListener((o,a,b)->edited());
            group.valueProperty().addListener((o,a,b)->edited());
            app.show(item.title(),scroll); load();
        }

        private Filters selected() {
            String value=group.getValue();
            return new Filters(from.getValue(),to.getValue(),Objects.equals(all,value)?null:value);
        }
        private void edited() {
            if(!loading && shown!=null)
                feedback.setText(shown.filters().equals(selected())?"":I18n.text("Примените выбранные фильтры для экспорта."));
            updateExports();
        }
        private void updateExports() {
            boolean ready=!loading && shown!=null && shown.filters().equals(selected());
            export.setDisable(!ready || saving);
            for(Button button:pngButtons) button.setDisable(!ready || shown.marks()==0);
        }
        private void load() {
            if(loading) return;
            Filters chosen=selected();
            loading=true; filters.setDisable(true); feedback.setText(""); updateExports();
            app.run(null,()->AnalyticsData.load(app.db,chosen),data->{
                group.getItems().setAll(all); group.getItems().addAll(data.classes());
                group.setValue(chosen.group()==null?all:chosen.group());
                shown=data; buildCards(data);
                loading=false; filters.setDisable(false); updateExports();
            },message->{
                shown=null; metrics.getChildren().clear(); plots.getChildren().clear(); cards.clear(); pngButtons.clear();
                loading=false; filters.setDisable(false); feedback.setText(message); updateExports();
            });
        }
        private void buildCards(AnalyticsData data) {
            metrics.getChildren().clear();
            metric(0,"Средний балл",number(data.average()));
            metric(1,"Выставлено оценок",Long.toString(data.marks()));
            metric(2,"Посещаемость",data.attendance()==null?"—":number(data.attendance())+" %");
            cards.clear(); pngButtons.clear();
            for(Plot plot:Plot.values()) {
                String title=I18n.text(plot.title);
                var name=label(title,"plot-title"); name.setMinWidth(0); HBox.setHgrow(name,Priority.ALWAYS);
                var png=new Button("PNG ↓"); png.setId("png-"+plot.ordinal());
                png.getStyleClass().addAll("secondary","plot-download"); png.setMinWidth(Region.USE_PREF_SIZE);
                png.setAccessibleText(I18n.text("Сохранить график")+" · "+title);
                var header=bar(name,spacer(),png);
                Node visual;
                if(data.marks()==0) {
                    var empty=new StackPane(label("За период нет оценок","muted")); empty.setMinHeight(173); visual=empty;
                } else visual=AnalyticsCharts.create(plot,data.series().get(plot));
                var card=box(6,header,visual); card.getStyleClass().addAll("panel","plot-card");
                card.setMaxWidth(Double.MAX_VALUE); card.setMinWidth(0);
                png.setOnAction(e->savePng(title,png,card)); pngButtons.add(png); cards.add(card);
            }
            placeCards();
        }
        private void metric(int col,String title,String value) {
            var card=box(4,label(title,"metric-caption"),label(value,"metric-value"));
            card.getStyleClass().addAll("panel","metric-card"); card.setMaxWidth(Double.MAX_VALUE);
            metrics.add(card,col,0);
        }
        private String number(BigDecimal value) {
            if(value==null) return "—";
            String n=value.toPlainString(); return I18n.language().equals("ru")?n.replace('.',','):n;
        }
        private void arrange(int count) {
            if(count==plotColumns) return;
            plotColumns=count; plots.getColumnConstraints().clear(); columns(plots,count); placeCards();
        }
        private void placeCards() {
            plots.getChildren().clear();
            for(int i=0;i<cards.size();i++) plots.add(cards.get(i),i%plotColumns,i/plotColumns);
        }
        private void savePng(String title,Button button,VBox card) {
            File file=app.exportTarget(title,"png"); if(file==null) return;
            try {
                button.setVisible(false); Ui.png(file.toPath(),card);
                app.message(I18n.format("График сохранён: %s",file.getName()));
            } catch(Exception ex) { feedback.setText(Model.error(ex)); }
            finally { button.setVisible(true); }
        }
        private void saveExcel() {
            AnalyticsData data=shown;
            if(data==null || !data.filters().equals(selected()) || loading || saving) return;
            File file=app.exportTarget("Обзор успеваемости","xlsx"); if(file==null) return;
            String language=I18n.language();
            saving=true; updateExports();
            app.run(null,()->{AnalyticsWorkbook.save(file.toPath(),data,language);return file;},saved->{
                saving=false; updateExports();
                if(filters.getScene()!=null) app.message(I18n.format("Сохранено: %s",saved.getName()));
            },message->{saving=false; updateExports(); feedback.setText(message);});
        }
    }
}
