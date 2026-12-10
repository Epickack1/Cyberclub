package ru.mirea.cyberclub.android.ui;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;
import ru.mirea.cyberclub.android.BuildConfig;
import ru.mirea.cyberclub.android.model.ApiModels.*;
import ru.mirea.cyberclub.android.net.ApiCalls.HttpError;
import ru.mirea.cyberclub.android.net.ApiProvider;
import ru.mirea.cyberclub.android.net.CyberClubApi;
import ru.mirea.cyberclub.android.util.BookingText;
import ru.mirea.cyberclub.android.util.PasswordValidator;
import static ru.mirea.cyberclub.android.net.ApiCalls.execute;

public final class MainActivity extends AppCompatActivity {
    static final int INK = Color.rgb(21, 39, 33);
    static final int MUTED = Color.rgb(76, 96, 84);
    static final int PAPER = Color.rgb(243, 246, 242);
    static final int ACCENT = Color.rgb(36, 87, 68);
    static final Gson JSON = new Gson();
    private static final DateTimeFormatter BIRTH_DATE = DateTimeFormatter.ofPattern("dd.MM.uuuu")
        .withResolverStyle(ResolverStyle.STRICT);
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final OnBackPressedCallback backHandler = new OnBackPressedCallback(false) {
        @Override public void handleOnBackPressed() {
            if (back != null) back.run();
        }
    };
    private Runnable back;
    private int screen;
    private int pending;
    private boolean registering;
    LinearLayout root;
    private ProgressBar progress;
    ApiProvider provider;
    CyberClubApi api;
    BookingScreens bookings;
    AdminScreens admin;

    private final androidx.activity.result.ActivityResultLauncher<String[]> openCsv =
        registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
            if (uri != null && bookings != null) bookings.importCsv(uri);
        });
    private final androidx.activity.result.ActivityResultLauncher<String> saveCsv =
        registerForActivityResult(new ActivityResultContracts.CreateDocument("text/csv"), uri -> {
            if (uri != null && bookings != null) bookings.exportCsv(uri);
        });

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView())
            .setAppearanceLightStatusBars(true);
        getOnBackPressedDispatcher().addCallback(this, backHandler);
        provider = new ApiProvider(this, BuildConfig.API_BASE_URL);
        api = provider.secureApi();
        bookings = new BookingScreens(this);
        admin = new AdminScreens(this);
        login("");
        async(() -> {
            String saved = provider.session().refreshToken();
            if (saved == null) return false;
            provider.session().apply(execute(provider.publicApi().refresh(new RefreshRequest(saved))));
            return true;
        }, restored -> { if (restored) home(); }, error -> {
            if (error instanceof HttpError) provider.session().clear();
            login("Сессию восстановить не удалось. Войдите снова.");
        });
    }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    void pickCsv() { openCsv.launch(new String[]{"text/*", "application/csv", "application/octet-stream"}); }
    void saveCsv() { saveCsv.launch("cyberclub-bookings.csv"); }
    CurrentUser user() { return provider.session().user(); }
    boolean canEdit() { return user() != null && (user().has("ADMIN") || user().has("OPERATOR")); }
    boolean isAdmin() { return user() != null && user().has("ADMIN"); }
    boolean isClient() { return user() != null && user().has("CLIENT"); }

    void screen(String title, Runnable previous) {
        screen++;
        back = previous;
        backHandler.setEnabled(previous != null);
        root = column();
        root.setBackgroundColor(PAPER);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view,insets) -> {
            var bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            return insets;
        });
        setContentView(root);
        ViewCompat.requestApplyInsets(root);
        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(INK);
        header.setPadding(dp(16),dp(10),dp(16),dp(10));
        if (previous != null) {
            TextView arrow = label("‹", 29, Color.WHITE);
            arrow.setContentDescription("Назад");
            arrow.setGravity(Gravity.CENTER);
            header.addView(arrow, new LinearLayout.LayoutParams(dp(42),dp(47)));
            arrow.setOnClickListener(v -> previous.run());
        }
        TextView heading = label(title,24,Color.WHITE);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(header,new LinearLayout.LayoutParams(-1,-2));
        progress = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setVisibility(pending > 0 ? View.VISIBLE : View.INVISIBLE);
        root.addView(progress,new LinearLayout.LayoutParams(-1,dp(3)));
    }

    LinearLayout scrolling() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = column();
        content.setPadding(dp(20),dp(16),dp(20),dp(20));
        scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        return content;
    }

    LinearLayout column() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }

    LinearLayout row() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        return box;
    }

    int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    TextView label(String value,int size,int color) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        return text;
    }

    void paragraph(LinearLayout box,String text) {
        TextView view = label(text,16,MUTED);
        view.setPadding(0,dp(7),0,dp(7));
        box.addView(view);
    }

    void card(LinearLayout box,String title,String body,Runnable action) {
        LinearLayout card = column();
        card.setPadding(dp(15),dp(12),dp(15),dp(12));
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.WHITE);
        background.setCornerRadius(dp(12));
        background.setStroke(dp(1),Color.rgb(218,228,219));
        card.setBackground(background);
        TextView heading = label(title,18,INK);
        heading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        card.addView(heading);
        if (!body.isBlank()) paragraph(card, body);
        var lp = new LinearLayout.LayoutParams(-1,-2);
        lp.bottomMargin = dp(8);
        box.addView(card,lp);
        if (action != null) {
            card.setFocusable(true);
            card.setOnClickListener(v -> action.run());
        }
    }

    Button button(LinearLayout box,String title,Runnable run) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(title);
        button.setTextColor(Color.WHITE);
        button.setBackgroundTintList(ColorStateList.valueOf(ACCENT));
        boolean horizontal = box.getOrientation() == LinearLayout.HORIZONTAL;
        var params = horizontal ? new LinearLayout.LayoutParams(0,-2,1)
                                : new LinearLayout.LayoutParams(-1,-2);
        if (horizontal) params.setMargins(dp(2),0,dp(2),0);
        box.addView(button,params);
        button.setOnClickListener(v -> run.run());
        return button;
    }

    EditText field(LinearLayout box,String caption,String value,int type) {
        TextView name = label(caption,14,MUTED);
        name.setPadding(0,dp(8),0,0);
        box.addView(name);
        EditText edit = new EditText(this);
        edit.setTextColor(INK);
        edit.setText(value);
        edit.setInputType(type);
        edit.setTextSize(16);
        edit.setSaveEnabled(type != (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD));
        name.setLabelFor(edit.getId() == View.NO_ID ? assignId(edit) : edit.getId());
        box.addView(edit,new LinearLayout.LayoutParams(-1,-2));
        return edit;
    }

    private static int assignId(View view) {
        view.setId(View.generateViewId());
        return view.getId();
    }

    EditText text(LinearLayout box,String caption,String value) {
        return field(box,caption,value,InputType.TYPE_CLASS_TEXT);
    }

    EditText secret(LinearLayout box,String caption) {
        return field(box,caption,"",InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
    }

    static String value(EditText input) { return input.getText().toString().strip(); }
    static String password(EditText input) { return input.getText().toString(); }
    static String show(String value) { return value == null || value.isBlank() ? "—" : value; }
    static JsonObject payload(Map<String,?> fields) { return JSON.toJsonTree(fields).getAsJsonObject(); }

    void message(String text) {
        new AlertDialog.Builder(this).setMessage(text).setPositiveButton("ОК", null).show();
    }

    void confirm(String text,Runnable action) {
        new AlertDialog.Builder(this).setMessage(text).setNegativeButton("Отмена",null)
            .setPositiveButton("Подтвердить",(d,w) -> action.run()).show();
    }

    void form(String title, LinearLayout fields, Consumer<AlertDialog> submit) {
        var scroll = new ScrollView(this);
        fields.setPadding(dp(20),0,dp(20),dp(10));
        scroll.addView(fields);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(scroll)
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            .setOnClickListener(v -> submit.accept(dialog)));
        dialog.show();
    }

    <T> void async(Callable<T> work,Consumer<T> success) {
        async(work,success,this::error);
    }

    <T> void async(Callable<T> work,Consumer<T> success,Consumer<Exception> failure) {
        int owner = screen;
        pending++;
        progress.setVisibility(View.VISIBLE);
        worker.execute(() -> {
            try {
                T result = work.call();
                runOnUiThread(() -> finishRequest(owner, () -> success.accept(result)));
            } catch (Exception ex) {
                runOnUiThread(() -> finishRequest(owner, () -> failure.accept(ex)));
            }
        });
    }

    private void finishRequest(int owner,Runnable result) {
        if (isDestroyed() || isFinishing()) return;
        pending--;
        progress.setVisibility(pending > 0 ? View.VISIBLE : View.INVISIBLE);
        if (owner == screen) result.run();
    }

    void error(Exception ex) {
        if (ex instanceof HttpError http && http.status == 401 && provider.session().accessToken() == null) {
            login("Сессия истекла. Войдите снова.");
        } else {
            showRequestError(ex);
        }
    }

    private void showRequestError(Exception ex) {
        message(ex instanceof IOException && !(ex instanceof HttpError)
            ? "Связь с CyberClub недоступна. Проверьте запуск КР3 и адрес API."
            : show(ex.getMessage()));
    }

    void save(Callable<?> work,AlertDialog dialog,Runnable after) {
        Button submit = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        submit.setEnabled(false);
        async(work, ignored -> { dialog.dismiss(); after.run(); },
              ex -> { submit.setEnabled(true); error(ex); });
    }

    private void login(String notice) {
        screen("CyberClub",null);
        LinearLayout content = scrolling();
        card(content,"Вход в систему","Бронирование игровых мест",null);
        if (!notice.isBlank()) paragraph(content,notice);
        EditText email = field(content,"Электронная почта","",InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText password = secret(content,"Пароль");
        Button signIn = button(content,"Войти",() -> {});
        Button signUp = button(content,"Зарегистрироваться",() -> register(value(email),() -> login(""),false));
        signIn.setOnClickListener(v -> {
            String username = value(email);
            String supplied = password(password);
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(username).matches() || supplied.isEmpty()) {
                message("Укажите почту и пароль.");
                return;
            }
            signIn.setEnabled(false);
            signUp.setEnabled(false);
            async(() -> {
                provider.session().apply(execute(provider.publicApi().login(new LoginRequest(username,supplied))));
                return true;
            }, ignored -> { password.setText(""); home(); }, ex -> {
                signIn.setEnabled(true);
                signUp.setEnabled(true);
                showRequestError(ex);
            });
        });
    }

    void registerClient(Runnable returnToUsers) {
        register("",returnToUsers,true);
    }

    private void register(String suggestedEmail,Runnable previous,boolean byAdmin) {
        screen(byAdmin ? "Создать клиента" : "Регистрация",() -> { if (!registering) previous.run(); });
        LinearLayout content = scrolling();
        EditText nickname = text(content,"Ник","");
        EditText fullName = text(content,"ФИО","");
        EditText phone = field(content,"Телефон (+7XXXXXXXXXX)","",InputType.TYPE_CLASS_PHONE);
        EditText email = field(content,"Электронная почта",suggestedEmail,
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText birthDate = text(content,"Дата рождения (дд.мм.гггг)","");
        EditText secret = secret(content,byAdmin ? "Временный пароль" : "Пароль");
        EditText repeat = secret(content,"Повторите пароль");
        Button submit = button(content,"Создать аккаунт",() -> {});
        submit.setOnClickListener(v -> {
            String username = value(email);
            String supplied = password(secret);
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(username).matches()) {
                message("Укажите корректный адрес электронной почты.");
                return;
            }
            String validation = PasswordValidator.validate(supplied,username);
            if (validation != null) { message(validation); return; }
            if (!supplied.equals(password(repeat))) { message("Пароли не совпадают."); return; }
            LocalDate birthday;
            try {
                birthday = LocalDate.parse(value(birthDate),BIRTH_DATE);
            } catch (DateTimeParseException e) {
                message("Укажите дату рождения в формате дд.мм.гггг.");
                return;
            }
            JsonObject request = payload(Map.of("nickname",value(nickname),"fullName",value(fullName),
                "phone",value(phone),"email",username,"birthDate",birthday.toString(),"password",supplied));
            registering = true;
            submit.setEnabled(false);
            async(() -> {
                if (byAdmin) execute(api.createClient(request));
                else provider.session().apply(execute(provider.publicApi().register(request)));
                return true;
            }, ignored -> {
                registering = false;
                if (byAdmin) {
                    previous.run();
                    message("Клиент создан. При первом входе ему нужно сменить временный пароль.");
                } else home();
            }, ex -> {
                registering = false;
                submit.setEnabled(true);
                if (byAdmin) error(ex);
                else showRequestError(ex);
            });
        });
    }

    void home() {
        CurrentUser user = user();
        if (user == null) { login(""); return; }
        if (user.mustChangePassword) { changePassword(true); return; }
        screen("CyberClub",null);
        LinearLayout content = scrolling();
        card(content,show(user.displayName),user.email + "\n" + roles(user.roles),null);
        if (!isClient()) card(content,"Аналитика","Сводка и распределение бронирований",this::analytics);
        card(content,isClient() ? "Мои бронирования" : "Бронирования","Список и карточки записей",bookings::open);
        card(content,"Игровые места","Справочник мест и тарифов",admin::stations);
        if (isAdmin()) {
            card(content,"Пользователи","Учётные записи и роли",admin::users);
            card(content,"Журнал аудита","События системы",admin::audit);
        }
        button(content,"Сменить пароль",() -> changePassword(false));
        button(content,"Выйти",this::logout);
    }

    static String roles(java.util.Set<String> roles) {
        return roles == null ? "" : roles.stream().sorted().map(role -> switch (role) {
            case "ADMIN" -> "Администратор";
            case "OPERATOR" -> "Оператор";
            case "VIEWER" -> "Наблюдатель";
            case "CLIENT" -> "Клиент";
            default -> role;
        }).collect(java.util.stream.Collectors.joining(", "));
    }

    private void analytics() {
        screen("Аналитика",this::home);
        LinearLayout box = scrolling();
        async(() -> execute(api.analytics()), summary -> {
            card(box,"Бронирования","Всего: " + summary.totalBookings + "\nАктивных: " +
                summary.activeBookings + "\nВ архиве: " + summary.archivedBookings +
                "\nОплачено: " + summary.paidBookings,null);
            card(box,"Стоимость","Средняя: " + summary.averagePrice + " ₽\nВыручка: " + summary.completedRevenue + " ₽",null);
            groups(box,"По игровым местам",summary.byStation,false);
            groups(box,"По статусам",summary.byStatus,true);
            groups(box,"По риску неоплаты",summary.byRiskLevel,false);
        }, error -> {
            error(error);
            button(box,"Повторить",this::analytics);
        });
    }

    private void groups(LinearLayout box,String title,Map<String,Long> values,boolean statuses) {
        if (values == null || values.isEmpty()) { card(box,title,"Нет данных",null); return; }
        StringBuilder text = new StringBuilder();
        values.forEach((key,count) -> text.append(statuses ? BookingText.status(key) : switch (key) {
                case "NONE" -> "Нет";
                case "LOW" -> "Низкий";
                case "MEDIUM" -> "Средний";
                case "HIGH" -> "Высокий";
                default -> key;
            }).append(" — ").append(count).append('\n'));
        card(box,title,text.toString().strip(),null);
    }

    private void changePassword(boolean required) {
        screen("Смена пароля",required ? null : this::home);
        LinearLayout content = scrolling();
        if (required) paragraph(content,"Замените временный пароль, чтобы продолжить.");
        EditText old = secret(content,"Текущий пароль");
        EditText next = secret(content,"Новый пароль");
        EditText confirm = secret(content,"Повторите новый пароль");
        Button save = button(content,"Сменить пароль",() -> {});
        save.setOnClickListener(v -> {
            String username = user().email;
            String oldValue = password(old), newValue = password(next);
            String validation = PasswordValidator.validate(newValue,username);
            if (validation != null) { message(validation); return; }
            if (!newValue.equals(password(confirm))) { message("Новые пароли не совпадают."); return; }
            save.setEnabled(false);
            async(() -> {
                execute(api.password(payload(Map.of("currentPassword",oldValue,"newPassword",newValue))));
                provider.session().clear();
                provider.session().apply(execute(provider.publicApi().login(new LoginRequest(username,newValue))));
                return true;
            }, ignored -> home(), ex -> {
                if (user() == null) login("Войдите с новым паролем.");
                else { save.setEnabled(true); error(ex); }
            });
        });
        if (required) button(content,"Выйти",this::logout);
    }

    private void logout() {
        async(() -> {
            synchronized (provider.session().refreshLock()) {
                String token = provider.session().refreshToken();
                provider.session().clear();
                if (token != null) execute(provider.publicApi().logout(new RefreshRequest(token)));
            }
            return true;
        }, result -> login("Вы вышли из системы."), ex -> login("Локальная сессия закрыта."));
    }
}
