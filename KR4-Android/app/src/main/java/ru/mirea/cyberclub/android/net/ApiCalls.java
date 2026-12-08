package ru.mirea.cyberclub.android.net;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import okhttp3.ResponseBody;
import retrofit2.Call;

public final class ApiCalls {
    private ApiCalls() {}

    public static final class HttpError extends IOException {
        public final int status;
        HttpError(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    public static <T> T execute(Call<T> call) throws IOException {
        var response = call.execute();
        if (response.isSuccessful()) return response.body();
        String message = switch (response.code()) {
            case 401 -> "Проверьте почту и пароль или войдите снова";
            case 403 -> "Недостаточно прав для этой операции";
            case 409 -> "Данные изменились. Обновите экран и повторите операцию";
            default -> "Ошибка сервера HTTP " + response.code();
        };
        try (ResponseBody error = response.errorBody()) {
            if (error != null) {
                JsonObject json = JsonParser.parseString(error.string()).getAsJsonObject();
                if (json.has("message") && json.get("message").isJsonPrimitive()) {
                    message = json.get("message").getAsString();
                }
            }
        } catch (RuntimeException ignored) {
            // Сохраняем сообщение по HTTP-коду для ответа без корректного JSON.
        }
        throw new HttpError(response.code(), message);
    }
}
