package journal.features;

import journal.*;
import static journal.Model.*;
import journal.Model.Menu;
import static journal.Ui.*;
import javafx.scene.control.*;

public final class Settings implements Feature {
    public void open(Desktop app,Menu m){
        if(m.key().equals("password"))password(app,m);else preferences(app,m);
    }
    private ComboBox<String> choice(String normal,String other,boolean selected){
        var b=new ComboBox<String>();b.getItems().addAll(I18n.text(normal),I18n.text(other));b.getSelectionModel().select(selected?1:0);return b;
    }
    private void preferences(Desktop app,Menu m){
        Profile p=app.session.profile();var theme=choice("Светлая","Тёмная","dark".equals(p.theme()));
        var size=choice("Обычный","Увеличенный","large".equals(p.size()));var density=choice("Обычная","Компактная","compact".equals(p.density()));
        var language=languagePicker(p.language(),"language");
        theme.setId("theme");size.setId("font-size");density.setId("density");var save=new Button(I18n.text("Сохранить"));save.setId("save-settings");save.getStyleClass().add("primary");
        var error=label("","error");var panel=panel(field("Язык интерфейса",language),field("Цветовая тема",theme),field("Размер шрифта",size),field("Плотность таблиц",density),save,error);
        panel.setMaxWidth(560);
        save.setOnAction(e->{
            String a=theme.getSelectionModel().getSelectedIndex()==1?"dark":"light";
            String b=size.getSelectionModel().getSelectedIndex()==1?"large":"normal";
            String c=density.getSelectionModel().getSelectedIndex()==1?"compact":"normal";
            String code=selectedLanguage(language);
            app.run(save,()->app.db.preferences(a,b,c,code),profile->{
                app.savedPreferences(profile);preferences(app,m);app.message("Настройки сохранены");
            },error::setText);
        });app.show(m.title(),scroll(panel));
    }
    private void password(Desktop app,Menu m){
        var old=new PasswordField();var next=new PasswordField();var again=new PasswordField();
        old.setId("old-password");next.setId("new-password");again.setId("repeat-password");
        var save=new Button(I18n.text("Сменить пароль"));save.getStyleClass().add("primary");save.setId("save-password");var error=label("","error");
        var panel=panel(field("Текущий пароль",old),field("Новый пароль",next),field("Повторите новый пароль",again),save,error);panel.setMaxWidth(560);
        save.setOnAction(e->{
            String before=old.getText(),after=next.getText();
            if(!after.equals(again.getText())){error.setText(I18n.text("Новые пароли должны совпадать."));return;}
            app.run(save,()->{app.db.password(before,after);return null;},v->{old.clear();next.clear();again.clear();error.setText("");app.message("Пароль изменён");},error::setText);
        });app.show(m.title(),scroll(panel));
    }
}
