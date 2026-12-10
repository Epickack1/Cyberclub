package ru.mirea.cyberclub.android.ui;

import android.text.InputType;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import com.google.gson.JsonObject;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import ru.mirea.cyberclub.android.model.ApiModels.*;
import ru.mirea.cyberclub.android.util.PasswordValidator;
import static ru.mirea.cyberclub.android.net.ApiCalls.execute;
import static ru.mirea.cyberclub.android.ui.MainActivity.*;

final class AdminScreens {
    private static final String[] STATION_TYPES = {"STANDARD","VIP","BOOTCAMP","CONSOLE"};
    private static final List<String> STAFF_ROLES = List.of("VIEWER","OPERATOR","ADMIN");
    private static final List<String> NEW_USER_ROLES = List.of("VIEWER","OPERATOR","ADMIN","CLIENT");
    private final MainActivity ui;

    AdminScreens(MainActivity ui) { this.ui = ui; }

    void stations() {
        ui.screen("Игровые места",ui::home);
        LinearLayout box = ui.scrolling();
        if (ui.isAdmin()) ui.button(box,"Создать место",() -> stationForm(null));
        ui.button(box,"Обновить",this::stations);
        boolean self = ui.isClient();
        ui.async(() -> execute(self ? ui.api.myStations() : ui.api.stations(false)), stations -> {
            if (stations.isEmpty()) ui.paragraph(box,"Игровых мест пока нет.");
            for (Station place : stations) {
                ui.card(box,place.name + " · " + place.typeTitle,place.hourlyRate + " ₽/ч · " +
                    (place.active ? "Доступно" : "Отключено") + "\n" + show(place.specs),
                    ui.isAdmin() ? () -> stationActions(place) : null);
            }
        });
    }

    private void stationActions(Station place) {
        new AlertDialog.Builder(ui).setTitle(place.name).setItems(
            new String[]{"Редактировать",place.active ? "Отключить" : "Включить"},(dialog,which) -> {
                if (which == 0) stationForm(place);
                else ui.confirm((place.active ? "Отключить " : "Включить ") + place.name + "?",
                    () -> ui.async(() -> execute(ui.api.stationActive(place.id,
                        payload(Map.of("active",!place.active)))), ignored -> stations()));
            }).setNegativeButton("Отмена",null).show();
    }

    private void stationForm(Station place) {
        LinearLayout form = ui.column();
        EditText name = ui.text(form,"Название места",place == null ? "" : place.name);
        Spinner type = ui.bookings.options(form,"Зона",STATION_TYPES,
            new String[]{"Стандарт","VIP","Буткемп","Консоль"},place == null ? null : place.type);
        EditText price = ui.field(form,"Тариф, ₽/ч",place == null ? "" : place.hourlyRate.toPlainString(),
            InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText specs = ui.text(form,"Характеристики",place == null || place.specs == null ? "" : place.specs);
        ui.form(place == null ? "Создать место" : "Редактировать место",form,dialog -> {
            if (!validStationName(value(name)) || value(specs).length() > 255) {
                ui.message("Название: 2–20 заглавных латинских букв, цифр или дефисов. Характеристики — до 255 символов.");
                return;
            }
            BigDecimal rate;
            try {
                rate = new BigDecimal(value(price).replace(',','.'));
                if (rate.compareTo(new BigDecimal("0.01")) < 0 || rate.compareTo(new BigDecimal("100000")) > 0) {
                    throw new NumberFormatException();
                }
            } catch (NumberFormatException ex) {
                ui.message("Тариф должен быть от 0,01 до 100 000 ₽/ч."); return;
            }
            JsonObject request = payload(Map.of("name",value(name),"type",STATION_TYPES[type.getSelectedItemPosition()],
                "hourlyRate",rate,"specs",value(specs)));
            if (place != null) request.addProperty("version",place.version);
            ui.save(() -> execute(place == null ? ui.api.createStation(request) :
                ui.api.editStation(place.id,request)),dialog,this::stations);
        });
    }

    private static boolean validStationName(String name) { return name.matches("[A-Z0-9-]{2,20}"); }

    void users() { users("",0); }

    private void users(String query,int page) {
        ui.screen("Пользователи",ui::home);
        LinearLayout box = ui.scrolling();
        EditText search = ui.text(box,"Поиск по имени или почте",query);
        LinearLayout actions = ui.row();
        box.addView(actions);
        ui.button(actions,"Найти",() -> users(value(search),0));
        ui.button(actions,"Создать",() -> userForm(null,query,page));
        ui.button(box,"Создать клиента",() -> ui.registerClient(() -> users(query,page)));
        ui.async(() -> execute(ui.api.users(query,page)), result -> {
            if (result.content.isEmpty()) ui.paragraph(box,"Пользователи не найдены.");
            for (CurrentUser person : result.content) {
                ui.card(box,show(person.displayName),person.email + "\n" + roles(person.roles) +
                    "\n" + (person.enabled ? "Доступ открыт" : "Отключён"),() -> userActions(person,query,page));
            }
            pager(box,result,p -> users(query,p));
        });
    }

    private void userActions(CurrentUser person,String query,int page) {
        new AlertDialog.Builder(ui).setTitle(person.email).setItems(
            new String[]{"Редактировать","Сбросить пароль"},(dialog,which) -> {
                if (which == 0) userForm(person,query,page);
                else ui.confirm("Сбросить пароль пользователя " + person.email + "?",
                    () -> ui.async(() -> execute(ui.api.resetPassword(person.id)), result ->
                        ui.message("Временный пароль (показывается один раз):\n" + result.temporaryPassword)));
            }).setNegativeButton("Отмена",null).show();
    }

    private void userForm(CurrentUser person,String query,int page) {
        LinearLayout form = ui.column();
        EditText email = ui.field(form,"Электронная почта",person == null ? "" : person.email,
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText name = ui.text(form,"Отображаемое имя",person == null ? "" : person.displayName);
        EditText supplied = person == null ? ui.secret(form,"Пароль") : null;
        boolean editingClient = person != null && person.has("CLIENT");
        List<String> editableRoles = person == null ? NEW_USER_ROLES : editingClient ? List.of() : STAFF_ROLES;
        if (editingClient) ui.paragraph(form,"Роль: Клиент");
        List<CheckBox> selections = new ArrayList<>();
        for (String code : editableRoles) {
            CheckBox check = new CheckBox(ui);
            check.setText(roles(java.util.Set.of(code)));
            check.setChecked(person == null ? "VIEWER".equals(code) : person.has(code));
            form.addView(check);
            selections.add(check);
        }
        CheckBox enabled = new CheckBox(ui);
        enabled.setText("Учётная запись включена");
        enabled.setChecked(person == null || person.enabled);
        if (person != null) form.addView(enabled);
        ui.form(person == null ? "Создать пользователя" : "Изменить пользователя",form,dialog -> {
            String username = value(email);
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(username).matches() || value(name).length() < 2) {
                ui.message("Укажите почту и имя минимум из двух символов."); return;
            }
            List<String> assigned = new ArrayList<>();
            if (editingClient) assigned.add("CLIENT");
            for (int i=0;i<editableRoles.size();i++) if (selections.get(i).isChecked()) assigned.add(editableRoles.get(i));
            if (assigned.isEmpty() || (assigned.contains("CLIENT") && assigned.size() > 1)) {
                ui.message("Выберите роли. Роль клиента используется отдельно от ролей сотрудников."); return;
            }
            JsonObject request = payload(Map.of("email",username,"displayName",value(name),"roles",assigned));
            if (person == null) {
                String actual = password(supplied);
                String validation = PasswordValidator.validate(actual,username);
                if (validation != null) { ui.message(validation); return; }
                request.addProperty("password",actual);
            } else {
                request.addProperty("enabled",enabled.isChecked());
                request.addProperty("version",person.version);
            }
            ui.save(() -> execute(person == null ? ui.api.createUser(request) : ui.api.editUser(person.id,request)),
                dialog, () -> {
                    if (person != null && person.id.equals(ui.user().id)) {
                        ui.async(() -> execute(ui.api.me()), current -> {
                            ui.provider.session().setUser(current);
                            ui.home();
                        });
                    } else users(query,page);
                });
        });
    }

    void audit() { audit("",0); }

    private void audit(String query,int page) {
        ui.screen("Журнал аудита",ui::home);
        LinearLayout box = ui.scrolling();
        EditText search = ui.text(box,"Поиск по журналу",query);
        ui.button(box,"Найти",() -> audit(value(search),0));
        ui.async(() -> execute(ui.api.audit(query,page)), result -> {
            if (result.content.isEmpty()) ui.paragraph(box,"События не найдены.");
            for (Audit event : result.content) {
                ui.card(box,show(event.summary),
                    show(event.occurredAt).replace('T',' ') + "\n" +
                    show(event.actorEmail) + " · " + show(event.eventType),null);
            }
            pager(box,result,p -> audit(query,p));
        });
    }

    private void pager(LinearLayout box,Page<?> data,IntConsumer change) {
        if (data.totalElements == 0) return;
        ui.paragraph(box,"Страница " + (data.page+1) + " из " + data.totalPages +
            " · всего " + data.totalElements);
        LinearLayout bar = ui.row();
        box.addView(bar);
        ui.button(bar,"‹ Назад",() -> change.accept(data.page-1)).setEnabled(data.page > 0);
        ui.button(bar,"Дальше ›",() -> change.accept(data.page+1)).setEnabled(data.page+1 < data.totalPages);
    }
}
