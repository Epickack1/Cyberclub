package ru.mirea.cyberclub.android.ui;

import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import com.google.gson.JsonObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import ru.mirea.cyberclub.android.model.ApiModels.*;
import ru.mirea.cyberclub.android.util.BookingText;
import static ru.mirea.cyberclub.android.net.ApiCalls.execute;
import static ru.mirea.cyberclub.android.ui.MainActivity.*;

final class BookingScreens {
    private static final int PAGE_SIZE = 10;
    private static final String[] STATUSES = {"CREATED","CONFIRMED","ACTIVE","COMPLETED","CANCELLED"};
    private static final String[] TYPES = {"STANDARD","VIP","BOOTCAMP","CONSOLE"};
    private static final String[] RISKS = {"NONE","LOW","MEDIUM","HIGH"};
    private static final String[] ARCHIVES = {"ACTIVE","ARCHIVED","ALL"};
    private static final String[] BULK = {"ARCHIVE","RESTORE","SET_STATUS","ADD_TAG","REMOVE_TAG"};

    private final MainActivity ui;
    private final Map<String,String> filter = new LinkedHashMap<>();
    private final Set<String> selected = new LinkedHashSet<>();
    private int page;
    private Map<String,String> exportFilter = Map.of();
    private boolean selecting;

    BookingScreens(MainActivity ui) { this.ui = ui; }

    void open() {
        page = 0;
        filter.clear();
        selected.clear();
        selecting = false;
        list();
    }

    private void list() {
        ui.screen(ui.isClient() ? "Мои бронирования" : "Бронирования",ui::home);
        LinearLayout tools = ui.column();
        tools.setPadding(ui.dp(12),0,ui.dp(12),0);
        ui.root.addView(tools);
        if (!ui.isClient()) {
            LinearLayout search = ui.row();
            EditText input = new EditText(ui);
            input.setSingleLine(true);
            input.setHint("Поиск по броням");
            input.setText(filter.getOrDefault("q",""));
            search.addView(input,new LinearLayout.LayoutParams(0,-2,2));
            ui.button(search,"Найти",() -> {
                putFilter("q",value(input));
                resetPage();
            });
            ui.button(search,"Фильтры",() -> {
                putFilter("q",value(input));
                filters();
            });
            tools.addView(search);
        }
        LinearLayout actions = ui.row();
        tools.addView(actions);
        if (ui.canEdit() || ui.isClient()) ui.button(actions,"Создать",() -> editBooking(null));
        if (ui.canEdit()) {
            ui.button(actions, selecting ? "Готово" : "Выбрать",() -> {
                selecting = !selecting;
                if (!selecting) selected.clear();
                list();
            });
            ui.button(actions,"Импорт",ui::pickCsv);
        }
        if (!ui.isClient()) ui.button(actions,"Экспорт",() -> {
            exportFilter = new LinkedHashMap<>(filter);
            ui.saveCsv();
        });
        if (selecting) ui.button(tools,"Действие с выбранными",this::bulk);

        SwipeRefreshLayout refresh = new SwipeRefreshLayout(ui);
        RecyclerView entries = new RecyclerView(ui);
        entries.setLayoutManager(new LinearLayoutManager(ui));
        entries.setClipToPadding(false);
        entries.setPadding(ui.dp(12),ui.dp(6),ui.dp(12),ui.dp(6));
        refresh.addView(entries);
        ui.root.addView(refresh,new LinearLayout.LayoutParams(-1,0,1));
        refresh.setOnRefreshListener(this::list);
        TextView info = ui.label("Загрузка…",14,MUTED);
        info.setPadding(ui.dp(14),0,ui.dp(14),0);
        ui.root.addView(info);
        LinearLayout pager = ui.row();
        pager.setPadding(ui.dp(10),0,ui.dp(10),0);
        ui.root.addView(pager);
        Button previous = ui.button(pager,"‹ Назад",() -> { page--; list(); });
        Button next = ui.button(pager,"Дальше ›",() -> { page++; list(); });
        previous.setEnabled(false);
        next.setEnabled(false);
        Map<String,String> request = new LinkedHashMap<>(filter);
        request.put("page",Integer.toString(page));
        request.put("size",Integer.toString(PAGE_SIZE));
        boolean self = ui.isClient();
        int currentPage = page;
        ui.async(() -> execute(self ? ui.api.myBookings(currentPage,PAGE_SIZE) : ui.api.bookings(request)), result -> {
            if (page > 0 && result.content.isEmpty()) { page = Math.max(0,result.totalPages-1); list(); return; }
            entries.setAdapter(new BookingAdapter(result.content));
            refresh.setRefreshing(false);
            info.setText(result.totalElements == 0
                ? ui.getString(ru.mirea.cyberclub.android.R.string.no_bookings)
                : ui.getString(ru.mirea.cyberclub.android.R.string.booking_page,
                    result.page+1,result.totalPages,result.totalElements));
            previous.setEnabled(page > 0);
            next.setEnabled(page+1 < result.totalPages);
        }, error -> {
            refresh.setRefreshing(false);
            info.setText("Потяните вниз, чтобы повторить загрузку");
            ui.error(error);
        });
    }

    private final class BookingAdapter extends RecyclerView.Adapter<BookingAdapter.Item> {
        private final List<Booking> rows;

        BookingAdapter(List<Booking> rows) { this.rows = rows; }

        final class Item extends RecyclerView.ViewHolder {
            final LinearLayout box;
            Item(LinearLayout view) { super(view); box = view; }
        }

        @Override public Item onCreateViewHolder(ViewGroup parent,int type) {
            LinearLayout box = ui.column();
            box.setLayoutParams(new RecyclerView.LayoutParams(-1,-2));
            return new Item(box);
        }

        @Override public void onBindViewHolder(Item item,int index) {
            Booking b = rows.get(index);
            item.box.removeAllViews();
            String title = "№ " + b.number + " · " + b.stationName;
            String description = BookingText.time(b.startTime) + " · " + show(b.statusTitle) +
                "\n" + (ui.isClient() ? "" : show(b.clientNickname) + " · ") +
                b.totalPrice + " ₽ · " + (b.paid ? "Оплачено" : "Не оплачено") +
                (b.archived ? " · Архив" : "");
            if (selecting) {
                CheckBox check = new CheckBox(ui);
                check.setText("Выбрать " + title);
                check.setChecked(selected.contains(b.id));
                check.setOnCheckedChangeListener((view,checked) -> {
                    if (checked) selected.add(b.id); else selected.remove(b.id);
                });
                item.box.addView(check);
            }
            ui.card(item.box,title,description,() -> {
                if (ui.isClient()) detail(b,List.of());
                else loadDetail(b.id);
            });
        }

        @Override public int getItemCount() { return rows.size(); }
    }

    private void putFilter(String key,String value) {
        if (value.isBlank()) filter.remove(key); else filter.put(key,value);
    }

    private void resetPage() {
        page = 0;
        selected.clear();
        list();
    }

    private void filters() {
        LinearLayout fields = ui.column();
        Spinner archive = options(fields,"Архив",ARCHIVES,new String[]{"Действующие","Только архив","Все"},filter.get("archive"));
        Spinner status = options(fields,"Статус",any(STATUSES),anyLabels(STATUSES),filter.get("status"));
        Spinner type = options(fields,"Зона",any(TYPES),any(TYPES),filter.get("stationType"));
        Spinner risk = options(fields,"Риск неоплаты",any(RISKS),
            new String[]{"Любой","Нет","Низкий","Средний","Высокий"},filter.get("riskLevel"));
        String[] paidValues = {"","true","false"};
        Spinner paid = options(fields,"Оплата",paidValues,new String[]{"Любая","Оплачено","Не оплачено"},filter.get("paid"));
        EditText tag = ui.text(fields,"Тег",filter.getOrDefault("tag",""));
        EditText from = ui.text(fields,"Дата от (ГГГГ-ММ-ДД)",filter.getOrDefault("from",""));
        EditText to = ui.text(fields,"Дата до (ГГГГ-ММ-ДД)",filter.getOrDefault("to",""));
        EditText price = ui.text(fields,"Стоимость от, ₽",filter.getOrDefault("price",""));
        ui.button(fields,"Сбросить",() -> {
            filter.clear();
            archive.setSelection(0); status.setSelection(0); type.setSelection(0);
            risk.setSelection(0); paid.setSelection(0);
            tag.setText(""); from.setText(""); to.setText(""); price.setText("");
        });
        ui.form("Фильтры",fields,dialog -> {
            try {
                if (!value(from).isEmpty()) LocalDate.parse(value(from));
                if (!value(to).isEmpty()) LocalDate.parse(value(to));
                if (!value(from).isEmpty() && !value(to).isEmpty()
                    && LocalDate.parse(value(to)).isBefore(LocalDate.parse(value(from)))) {
                    throw new IllegalArgumentException();
                }
                if (!value(price).isEmpty() && new java.math.BigDecimal(value(price).replace(',','.')).signum() < 0) {
                    throw new IllegalArgumentException();
                }
            } catch (IllegalArgumentException | DateTimeParseException ex) {
                ui.message("Проверьте даты и минимальную стоимость.");
                return;
            }
            putFilter("archive",chosen(archive,ARCHIVES));
            putFilter("status",chosen(status,any(STATUSES)));
            putFilter("stationType",chosen(type,any(TYPES)));
            putFilter("riskLevel",chosen(risk,any(RISKS)));
            putFilter("paid",chosen(paid,paidValues));
            putFilter("tag",value(tag));
            putFilter("from",value(from));
            putFilter("to",value(to));
            putFilter("price",value(price).replace(',','.'));
            putFilter("priceOp",value(price).isEmpty() ? "" : "GTE");
            dialog.dismiss();
            resetPage();
        });
    }

    private static String[] any(String[] values) {
        String[] result = new String[values.length+1];
        result[0] = "";
        System.arraycopy(values,0,result,1,values.length);
        return result;
    }

    private static String[] anyLabels(String[] statuses) {
        String[] labels = any(Arrays.stream(statuses).map(BookingText::status).toArray(String[]::new));
        labels[0] = "Любой";
        return labels;
    }

    Spinner options(LinearLayout fields,String label,String[] values,String[] labels,String current) {
        ui.paragraph(fields,label);
        Spinner spinner = new Spinner(ui);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(ui,android.R.layout.simple_spinner_item,labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(Math.max(0,Arrays.asList(values).indexOf(current)));
        fields.addView(spinner,new LinearLayout.LayoutParams(-1,ui.dp(46)));
        return spinner;
    }

    private static String chosen(Spinner spinner,String[] values) {
        return values[spinner.getSelectedItemPosition()];
    }

    private record Detail(Booking booking,List<Note> notes) {}

    private void loadDetail(String id) {
        ui.async(() -> new Detail(execute(ui.api.booking(id)),execute(ui.api.notes(id))),
            data -> detail(data.booking(),data.notes()));
    }

    private void detail(Booking b,List<Note> notes) {
        ui.screen("Бронь № " + b.number,this::list);
        LinearLayout box = ui.scrolling();
        ui.card(box,b.stationName + " · " + show(b.statusTitle),
            (ui.isClient() ? "" : show(b.clientFullName) + "\n") +
            BookingText.time(b.startTime) + " — " + BookingText.time(b.endTime) + "\n" +
            b.totalPrice + " ₽ · " + (b.paid ? "Оплачено" : "Не оплачено") +
            "\nРиск неоплаты: " + show(b.riskTitle) +
            "\nТеги: " + (b.tags == null || b.tags.isEmpty() ? "—" : String.join(", ",b.tags)) +
            "\nКомментарий: " + show(b.comment) + (b.archived ? "\nАрхивная запись" : ""),null);
        if (ui.isClient()) {
            if (!b.archived && ("CREATED".equals(b.status) || "CONFIRMED".equals(b.status))) {
                ui.button(box,"Отменить бронь",() -> ui.confirm("Отменить это бронирование?",
                    () -> ui.async(() -> execute(ui.api.cancelMyBooking(b.id)), ignored -> list())));
            }
            return;
        }
        if (ui.canEdit()) {
            if (!b.archived) {
                if ("CREATED".equals(b.status) || "CONFIRMED".equals(b.status)) ui.button(box,"Редактировать",() -> editBooking(b));
                if (transitions(b.status).length > 0) ui.button(box,"Изменить статус",() -> changeStatus(b));
                ui.button(box,"В архив",() -> ui.confirm("Архивировать бронь № " + b.number + "?",
                    () -> ui.async(() -> execute(ui.api.archive(b.id)), ignored -> list())));
            } else {
                ui.button(box,"Восстановить",() -> ui.async(() -> execute(ui.api.restore(b.id)), ignored -> loadDetail(b.id)));
                if (ui.isAdmin()) ui.button(box,"Удалить окончательно",() -> ui.confirm(
                    "Удалить бронь № " + b.number + " и её заметки окончательно?",
                    () -> ui.async(() -> execute(ui.api.deleteBooking(b.id)), ignored -> list())));
            }
        }
        ui.paragraph(box,"Заметки" + (notes.isEmpty() ? " · пока нет" : ""));
        for (Note note : notes) {
            ui.card(box,(note.pinned ? "Закреплено · " : "") + show(note.authorName),
                show(note.createdAt).replace('T',' ') + "\n" + note.body,
                ui.canEdit() && note.editable ? () -> noteActions(b,note) : null);
        }
        if (ui.canEdit()) ui.button(box,"Добавить заметку",() -> editNote(b,null));
    }

    private static String[] transitions(String status) {
        return switch (status) {
            case "CREATED" -> new String[]{"CONFIRMED","CANCELLED"};
            case "CONFIRMED" -> new String[]{"ACTIVE","CANCELLED"};
            case "ACTIVE" -> new String[]{"COMPLETED"};
            default -> new String[0];
        };
    }

    private void changeStatus(Booking b) {
        String[] values = transitions(b.status);
        String[] labels = Arrays.stream(values).map(BookingText::status).toArray(String[]::new);
        new AlertDialog.Builder(ui).setTitle("Новый статус").setItems(labels,(d,which) ->
            ui.async(() -> execute(ui.api.status(b.id,payload(Map.of("status",values[which],"version",b.version)))),
                ignored -> loadDetail(b.id))).setNegativeButton("Отмена",null).show();
    }

    private record References(List<Station> stations,List<Client> clients) {}

    private void editBooking(Booking booking) {
        boolean self = ui.isClient();
        ui.async(() -> new References(execute(self ? ui.api.myStations() : ui.api.stations(booking == null)),
            self || booking != null ? List.of() : execute(ui.api.clients())),
            references -> bookingForm(booking,self,references));
    }

    private void bookingForm(Booking booking,boolean self,References refs) {
        if (refs.stations().isEmpty() || (!self && booking == null && refs.clients().isEmpty())) {
            ui.message("Для брони нужны доступное игровое место и карточка клиента.");
            return;
        }
        LinearLayout fields = ui.column();
        List<Station> stations = refs.stations();
        String[] ids = stations.stream().map(s -> String.valueOf(s.id)).toArray(String[]::new);
        String[] names = stations.stream().map(s -> s.name + " · " + s.hourlyRate + " ₽/ч").toArray(String[]::new);
        Spinner station = options(fields,"Игровое место",ids,names,booking == null ? null : Long.toString(booking.stationId));
        List<Client> clients = refs.clients();
        String[] clientIds = clients.stream().map(c -> Long.toString(c.id)).toArray(String[]::new);
        Spinner client = !self && booking == null ? options(fields,"Клиент",clientIds,
            clients.stream().map(c -> c.nickname + " · " + c.fullName).toArray(String[]::new),null) : null;
        if (booking != null) ui.paragraph(fields,"Клиент: " + show(booking.clientFullName));
        LocalDateTime hour = LocalDateTime.now().plusHours(1).withMinute(0).withSecond(0).withNano(0);
        EditText start = ui.text(fields,"Начало (ГГГГ-ММ-ДД ЧЧ:ММ)",editableTime(booking == null ? hour.toString() : booking.startTime));
        EditText end = ui.text(fields,"Окончание (ГГГГ-ММ-ДД ЧЧ:ММ)",editableTime(booking == null ? hour.plusHours(1).toString() : booking.endTime));
        EditText comment = ui.text(fields,"Комментарий",booking == null || booking.comment == null ? "" : booking.comment);
        CheckBox paid = new CheckBox(ui);
        paid.setText("Оплачено");
        paid.setChecked(booking != null && booking.paid);
        if (!self) fields.addView(paid);
        EditText tags = self ? null : ui.text(fields,"Теги через запятую",
            booking == null || booking.tags == null ? "" : String.join(", ",booking.tags));
        ui.form(booking == null ? "Создать бронь" : "Редактировать бронь",fields,dialog -> {
            try {
                LocalDateTime startTime = LocalDateTime.parse(value(start).replace(' ','T'));
                LocalDateTime endTime = LocalDateTime.parse(value(end).replace(' ','T'));
                if (!endTime.isAfter(startTime) || value(comment).length() > 255) {
                    ui.message("Окончание должно быть позже начала. Комментарий — до 255 символов.");
                    return;
                }
                JsonObject request = payload(Map.of("stationId",Long.parseLong(chosen(station,ids)),
                    "startTime",startTime.toString(),"endTime",endTime.toString(),"comment",value(comment)));
                if (!self) {
                    request.addProperty("clientId",booking == null ? Long.parseLong(chosen(client,clientIds)) : booking.clientId);
                    request.addProperty("paid",paid.isChecked());
                    request.add("tags",JSON.toJsonTree(BookingText.tags(value(tags))));
                }
                if (booking != null) request.addProperty("version",booking.version);
                ui.save(() -> execute(self ? ui.api.createMyBooking(request) : booking == null ?
                    ui.api.createBooking(request) : ui.api.editBooking(booking.id,request)),
                    dialog,() -> { if (booking == null) resetPage(); else loadDetail(booking.id); });
            } catch (DateTimeParseException ex) {
                ui.message("Укажите дату и время, например 2026-12-10 18:30.");
            } catch (IllegalArgumentException ex) {
                ui.message(ex.getMessage());
            }
        });
    }

    private static String editableTime(String value) { return value.replace('T',' '); }

    private void noteActions(Booking b,Note note) {
        new AlertDialog.Builder(ui).setTitle("Заметка").setItems(
            new String[]{"Редактировать","Удалить"},(dialog,which) -> {
                if (which == 0) editNote(b,note);
                else ui.confirm("Удалить заметку?",() -> ui.async(
                    () -> execute(ui.api.deleteNote(b.id,note.id)), ignored -> loadDetail(b.id)));
            }).setNegativeButton("Отмена",null).show();
    }

    private void editNote(Booking b,Note note) {
        LinearLayout fields = ui.column();
        EditText body = ui.field(fields,"Текст",note == null ? "" : note.body,
            android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        CheckBox pinned = new CheckBox(ui);
        pinned.setText("Закрепить");
        pinned.setChecked(note != null && note.pinned);
        fields.addView(pinned);
        ui.form(note == null ? "Новая заметка" : "Редактировать заметку",fields,dialog -> {
            if (value(body).isEmpty() || value(body).length() > 2000) {
                ui.message("Введите от 1 до 2000 символов."); return;
            }
            JsonObject request = payload(Map.of("body",value(body),"pinned",pinned.isChecked()));
            if (note != null) request.addProperty("version",note.version);
            ui.save(() -> execute(note == null ? ui.api.createNote(b.id,request)
                : ui.api.editNote(b.id,note.id,request)),dialog,() -> loadDetail(b.id));
        });
    }

    private void bulk() {
        if (selected.isEmpty()) { ui.message("Отметьте хотя бы одну бронь."); return; }
        if (selected.size() > 500) { ui.message("Выберите не больше 500 записей."); return; }
        String[] labels = {"Архивировать","Восстановить","Изменить статус","Добавить тег","Удалить тег"};
        new AlertDialog.Builder(ui).setTitle("Выбрано: " + selected.size()).setItems(labels,(d,which) -> {
            String action = BULK[which];
            LinearLayout fields = ui.column();
            if (which < 2) {
                ui.confirm(labels[which] + " выбранные брони?",() -> sendBulk(action,null,null));
            } else if (which == 2) {
                Spinner status = options(fields,"Статус",STATUSES,
                    Arrays.stream(STATUSES).map(BookingText::status).toArray(String[]::new),null);
                ui.form(labels[which],fields,d2 -> {
                    d2.dismiss(); sendBulk(action,chosen(status,STATUSES),null);
                });
            } else {
                EditText tag = ui.text(fields,"Тег","");
                ui.form(labels[which],fields,d2 -> {
                    if (value(tag).isBlank() || value(tag).length() > 30 || value(tag).contains(",")) {
                        ui.message("Введите один тег от 1 до 30 символов."); return;
                    }
                    d2.dismiss();
                    sendBulk(action,null,value(tag));
                });
            }
        }).setNegativeButton("Отмена",null).show();
    }

    private void sendBulk(String action,String status,String tag) {
        JsonObject request = payload(Map.of("action",action,"ids",new ArrayList<>(selected)));
        if (status != null) request.addProperty("status",status);
        if (tag != null) request.addProperty("tag",tag);
        ui.async(() -> execute(ui.api.bulk(request)), result -> {
            StringBuilder details = new StringBuilder("Успешно: ").append(result.succeeded)
                .append(" из ").append(result.requested);
            if (result.failures != null) {
                details.append("\nОшибок: ").append(result.failures.size());
                result.failures.stream().limit(10).forEach(f -> details.append("\n").append(f.message));
            }
            resetPage();
            ui.message(details.toString());
        });
    }

    void importCsv(Uri uri) {
        ui.async(() -> {
            var output = new ByteArrayOutputStream();
            try (var input = ui.getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IOException("Не удалось открыть выбранный файл");
                byte[] buffer = new byte[8192];
                for (int count; (count = input.read(buffer)) != -1;) {
                    if (output.size()+count > 5*1024*1024) throw new IllegalArgumentException("CSV должен быть не больше 5 МБ");
                    output.write(buffer,0,count);
                }
            }
            if (output.size() == 0) throw new IllegalArgumentException("CSV пуст");
            var data = RequestBody.create(output.toByteArray(),MediaType.get("text/csv"));
            return MultipartBody.Part.createFormData("file","bookings.csv",data);
        }, part -> new AlertDialog.Builder(ui).setTitle("Режим импорта").setItems(
            new String[]{"Создать новые","Создать или обновить по номеру"},(d,i) ->
                preview(part,i == 0 ? "CREATE_ONLY" : "UPSERT_BY_NUMBER"))
            .setNegativeButton("Отмена",null).show());
    }

    private void preview(MultipartBody.Part file,String mode) {
        ui.async(() -> execute(ui.api.preview(file,mode)), check -> {
            StringBuilder summary = new StringBuilder("Строк: ").append(check.totalRows)
                .append("\nКорректных: ").append(check.validRows).append("\nОшибочных: ").append(check.invalidRows)
                .append("\nБудет создано: ").append(check.toCreate).append("\nБудет обновлено: ").append(check.toUpdate);
            if (check.issues != null) check.issues.stream().limit(12).forEach(issue ->
                summary.append("\nСтрока ").append(issue.row).append(": ").append(issue.message));
            if (check.invalidRows != 0 || check.totalRows == 0) { ui.message(summary.toString()); return; }
            new AlertDialog.Builder(ui).setTitle("Проверка CSV").setMessage(summary.toString())
                .setNegativeButton("Отмена",null).setPositiveButton("Импортировать",(d,w) ->
                    ui.async(() -> execute(ui.api.apply(file,mode)), result -> {
                        resetPage();
                        ui.message("Создано: " + result.created + "\nОбновлено: " + result.updated +
                            "\nПропущено: " + result.skipped);
                    })).show();
        });
    }

    void exportCsv(Uri uri) {
        Map<String,String> request = exportFilter;
        ui.async(() -> {
            try (var body = execute(ui.api.export(request))) {
                if (body == null) throw new IOException("Сервер не вернул файл");
                try (var output = ui.getContentResolver().openOutputStream(uri,"wt")) {
                    if (output == null) throw new IOException("Не удалось открыть файл");
                    byte[] buffer = new byte[8192];
                    var input = body.byteStream();
                    for (int count; (count = input.read(buffer)) != -1;) {
                        output.write(buffer,0,count);
                    }
                }
            }
            return true;
        }, ignored -> ui.message("CSV сохранён."));
    }
}
