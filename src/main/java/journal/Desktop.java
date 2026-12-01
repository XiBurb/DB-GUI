package journal;

import static journal.Model.*;
import journal.Model.Menu;
import static journal.Ui.*;
import javafx.application.*;
import javafx.concurrent.Task;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.canvas.*;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public class Desktop extends Application {
    public Db db;
    public Stage stage;
    public Session session;
    public final NativeModules modules=new NativeModules();
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{var t=new Thread(r,"journal-db");t.setDaemon(true);return t;});
    private final List<Scene> scenes=new ArrayList<>();
    private BorderPane frame;
    private VBox content;
    private Label heading, status;
    private String theme="light",size="normal",density="normal",stylesheet;
    private int generation;
    @Override public void start(Stage stage) throws Exception {
        this.stage=stage;db=new Db();
        I18n.select("ru");stage.setMinWidth(800);stage.setMinHeight(580);
        frame=new BorderPane();var scene=new Scene(frame,1210,780);
        stage.setScene(scene);style(scene);login();stage.show();
    }
    public <T> void run(Node lock,Db.Work<T> query,Consumer<T> done){run(lock,query,done,this::message);}
    public <T> void run(Node lock,Db.Work<T> query,Consumer<T> done,Consumer<String> error){
        int context=generation;if(lock!=null)lock.setDisable(true);
        var task=new Task<T>(){protected T call() throws Exception{return query.run();}};
        task.setOnSucceeded(e->{if(lock!=null)lock.setDisable(false);if(context==generation)done.accept(task.getValue());});
        task.setOnFailed(e->{if(lock!=null)lock.setDisable(false);if(context==generation)error.accept(Model.error(task.getException()));});
        worker.submit(task);
    }
    public java.io.File exportTarget(String title,String extension){return Ui.target(stage,title,extension);}
    public void message(String text){if(status!=null)status.setText(I18n.text(text));}
    public void problem(Window owner,String text){
        var alert=new Alert(Alert.AlertType.ERROR,I18n.text(text),ButtonType.OK);alert.initOwner(owner);alert.setHeaderText(I18n.text("Проверьте данные"));alert.showAndWait();
    }
    private void style(Scene s){
        scenes.add(s);reloadCss();apply(s);
        s.addEventFilter(KeyEvent.KEY_PRESSED,e->{if(e.getCode()==KeyCode.F5){reloadCss();message("Оформление обновлено");e.consume();}});
    }
    public void reloadCss(){
        try{
            stylesheet="data:text/css;base64,"+Base64.getEncoder().encodeToString(Files.readAllBytes(Model.file("assets/journal.css")));
            for(Scene scene:scenes)scene.getStylesheets().setAll(stylesheet);
        }catch(Exception e){message("Файл assets/journal.css недоступен.");}
    }
    private void apply(Scene s){
        var css=s.getRoot().getStyleClass();css.removeAll("dark","large","compact");
        if("dark".equals(theme))css.add("dark");if("large".equals(size))css.add("large");if("compact".equals(density))css.add("compact");
    }
    public void preferences(String theme,String size,String density){this.theme=theme;this.size=size;this.density=density;scenes.forEach(this::apply);}
    public Stage window(String title,Parent body,Window owner,int w,int h){
        Stage child=new Stage();child.setTitle(I18n.text(title));child.initOwner(owner);child.initModality(Modality.WINDOW_MODAL);
        Scene scene=new Scene(body,w,h);child.setScene(scene);style(scene);child.setOnHidden(e->scenes.remove(scene));
        child.setMinWidth(Math.min(w,530));child.setMinHeight(Math.min(h,350));return child;
    }
    private Canvas notebook(){
        Canvas canvas=new Canvas(300,125);var g=canvas.getGraphicsContext2D();
        g.setStroke(Color.web("#56877a"));g.setLineWidth(1);
        for(int x=0;x<300;x+=20)g.strokeLine(x,0,x,125);
        for(int y=5;y<125;y+=20)g.strokeLine(0,y,300,y);
        g.setStroke(Color.web("#e5c88d"));g.setLineWidth(3);
        double[] x={0,48,92,140,196,250,300},y={92,69,83,43,60,31,15};
        g.strokePolyline(x,y,x.length);return canvas;
    }
    private void login(){
        generation++;session=null;frame.setLeft(null);frame.setBottom(null);status=null;
        preferences("light","normal","normal");
        var brand=label("","cover-title");var subtitle=label("","cover-subtitle");
        var cover=box(26,brand,subtitle,notebook());
        cover.getStyleClass().add("cover");cover.setAlignment(Pos.CENTER_LEFT);cover.setMinWidth(300);
        var user=new TextField();user.setId("login");
        var pass=new PasswordField();pass.setId("password");
        var err=label("","error");err.setId("login-error");
        var lang=languagePicker(I18n.language(),"login-language");
        var title=label("","page-title");var nameLabel=label("","field-label");
        var passwordLabel=label("","field-label");var languageLabel=label("","field-label");
        Button enter=new Button();enter.setId("submit-login");enter.getStyleClass().add("primary");enter.setMaxWidth(Double.MAX_VALUE);enter.setDefaultButton(true);
        var form=box(17,title,field(nameLabel,user),field(passwordLabel,pass),field(languageLabel,lang),enter,err);
        Runnable translate=()->{
            stage.setTitle(I18n.text("Классный журнал"));brand.setText(I18n.text("Классный\nжурнал"));
            subtitle.setText(I18n.text("Уроки, успеваемость и отчёты"));user.setPromptText(I18n.text("Личный логин"));
            pass.setPromptText(I18n.text("Ваш пароль"));enter.setText(I18n.text("Войти"));err.setText("");
            title.setText(I18n.text("Вход в журнал"));nameLabel.setText(I18n.text("Логин"));
            passwordLabel.setText(I18n.text("Пароль"));languageLabel.setText(I18n.text("Язык интерфейса"));
        };
        lang.setOnAction(e->{I18n.select(selectedLanguage(lang));translate.run();});
        translate.run();
        enter.setOnAction(e->{String name=user.getText(),pw=pass.getText();err.setText("");
            run(form,()->db.login(name,pw),s->{pass.clear();session=s;home("tables");},s->{err.setText(s);pass.clear();pass.requestFocus();});});
        form.setMaxWidth(365);form.setMaxHeight(Region.USE_PREF_SIZE);
        var right=new StackPane(form);right.getStyleClass().add("login-right");right.setPadding(new Insets(40));
        var grid=grid();columns(grid,2);grid.setHgap(0);grid.add(cover,0,0);grid.add(right,1,0);GridPane.setVgrow(cover,Priority.ALWAYS);
        frame.setCenter(grid);Platform.runLater(user::requestFocus);
    }
    private List<Menu> children(String key){return session.menu().stream().filter(m->key.equals(m.parent())).toList();}
    public void savedPreferences(Profile profile){
        session=new Session(profile,session.menu());generation++;home("settings");
    }
    private void home(String groupKey){
        var profile=session.profile();I18n.select(profile.language());stage.setTitle(I18n.text("Классный журнал"));
        preferences(profile.theme(),profile.size(),profile.density());
        var nav=box(7,label("Классный журнал","brand"));nav.getStyleClass().add("sidebar");nav.setPrefWidth(225);
        var groupButtons=new ToggleGroup();
        for(Menu m:session.menu())if(m.parent()==null && !children(m.key()).isEmpty()){
            var b=new ToggleButton(I18n.text(m.title()));b.setId("nav-"+m.key());b.setToggleGroup(groupButtons);b.getStyleClass().add("nav");
            b.setMaxWidth(Double.MAX_VALUE);b.setAlignment(Pos.CENTER_LEFT);b.setOnAction(e->group(m));
            if(m.key().equals(groupKey))b.setSelected(true);
            nav.getChildren().add(b);
        }
        var grow=new Region();VBox.setVgrow(grow,Priority.ALWAYS);
        var out=button("Выход","logout","nav",()->run(frame,()->{db.logout();return null;},v->login()));
        nav.getChildren().addAll(grow,label(profile.display(),"profile"),label(profile.login(),"login-name"),out);
        heading=label("","page-title");content=box(16);content.getStyleClass().add("workspace");status=label("","status");status.setId("status");status.managedProperty().bind(status.textProperty().isNotEmpty());
        frame.setLeft(nav);frame.setCenter(content);group(session.menu().stream().filter(m->m.key().equals(groupKey)).findFirst().orElseThrow());
    }
    private void group(Menu group){
        var items=children(group.key());
        if(group.key().equals("refs") && !items.isEmpty()){open(items.getFirst());return;}
        var grid=grid();columns(grid,2);
        for(int i=0;i<items.size();i++){
            Menu m=items.get(i);
            var title=label(m.title(),"card-title");
            String detail=m.relation()==null?"Открыть":m.update()?"Просмотр и изменение":"Просмотр";
            var b=new Button();b.setId("card-"+m.key());b.getStyleClass().add("card");b.setMaxWidth(Double.MAX_VALUE);
            title.setWrapText(false);var description=label(detail,"muted");description.setWrapText(false);
            b.setPrefHeight(92);b.setMinHeight(92);b.setMaxHeight(92);
            b.setGraphic(box(8,title,description));b.setOnAction(e->open(m));grid.add(b,i%2,i/2);
        }
        show(group.key().equals("tables")?"Таблицы журнала":group.title(),scroll(grid));
    }
    public List<Menu> referenceItems(){return children("refs");}
    public void open(Menu item){
        run(null,()->db.access(item.key(),"read"),m->{
            try{modules.get(m).open(this,m);}catch(Exception e){message(Model.error(e));}
        });
    }
    public void show(String title,Node node){
        heading.setText(I18n.text(title));status.setText("");content.getChildren().setAll(heading,node,status);VBox.setVgrow(node,Priority.ALWAYS);
    }
    @Override public void stop(){
        worker.submit(()->{try{db.logout();}catch(Exception ignored){}});
        worker.shutdown();
    }
}
