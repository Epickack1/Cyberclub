package ru.mirea.cyberclub.android.net;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import okhttp3.MultipartBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.http.*;
import ru.mirea.cyberclub.android.model.ApiModels.*;

public interface CyberClubApi {
    @POST("auth/login") Call<AuthResponse> login(@Body LoginRequest request);
    @POST("auth/register") Call<AuthResponse> register(@Body JsonObject request);
    @POST("auth/refresh") Call<AuthResponse> refresh(@Body RefreshRequest request);
    @POST("auth/logout") Call<Void> logout(@Body RefreshRequest request);
    @GET("auth/me") Call<CurrentUser> me();
    @POST("auth/password") Call<Void> password(@Body JsonObject request);

    @GET("analytics/summary") Call<Analytics> analytics();
    @GET("clients") Call<List<Client>> clients();
    @GET("bookings") Call<Page<Booking>> bookings(@QueryMap Map<String,String> filter);
    @GET("bookings/{id}") Call<Booking> booking(@Path("id") String id);
    @POST("bookings") Call<Booking> createBooking(@Body JsonObject request);
    @PUT("bookings/{id}") Call<Booking> editBooking(@Path("id") String id, @Body JsonObject request);
    @POST("bookings/{id}/status") Call<Booking> status(@Path("id") String id, @Body JsonObject request);
    @DELETE("bookings/{id}") Call<Booking> archive(@Path("id") String id);
    @POST("bookings/{id}/restore") Call<Booking> restore(@Path("id") String id);
    @DELETE("bookings/{id}/permanent") Call<Void> deleteBooking(@Path("id") String id);
    @POST("bookings/bulk") Call<BulkResult> bulk(@Body JsonObject request);
    @GET("bookings/{id}/notes") Call<List<Note>> notes(@Path("id") String id);
    @POST("bookings/{id}/notes") Call<Note> createNote(@Path("id") String id, @Body JsonObject request);
    @PUT("bookings/{id}/notes/{note}") Call<Note> editNote(
        @Path("id") String id, @Path("note") String note, @Body JsonObject request);
    @DELETE("bookings/{id}/notes/{note}") Call<Void> deleteNote(@Path("id") String id, @Path("note") String note);
    @Streaming @GET("bookings/export") Call<ResponseBody> export(@QueryMap Map<String,String> filter);
    @Multipart @POST("bookings/import/preview") Call<ImportPreview> preview(
        @Part MultipartBody.Part file, @Query("mode") String mode);
    @Multipart @POST("bookings/import/apply") Call<ImportResult> apply(
        @Part MultipartBody.Part file, @Query("mode") String mode);

    @GET("stations") Call<List<Station>> stations(@Query("activeOnly") boolean active);
    @POST("stations") Call<Station> createStation(@Body JsonObject request);
    @PUT("stations/{id}") Call<Station> editStation(@Path("id") long id, @Body JsonObject request);
    @POST("stations/{id}/active") Call<Station> stationActive(@Path("id") long id, @Body JsonObject request);

    @GET("admin/users") Call<Page<CurrentUser>> users(@Query("q") String query, @Query("page") int page);
    @POST("admin/users") Call<CurrentUser> createUser(@Body JsonObject request);
    @POST("admin/users/clients") Call<CurrentUser> createClient(@Body JsonObject request);
    @PUT("admin/users/{id}") Call<CurrentUser> editUser(@Path("id") String id, @Body JsonObject request);
    @POST("admin/users/{id}/reset-password") Call<TempPassword> resetPassword(@Path("id") String id);
    @GET("admin/audit") Call<Page<Audit>> audit(@Query("q") String query, @Query("page") int page);

    @GET("me/bookings") Call<Page<Booking>> myBookings(@Query("page") int page, @Query("size") int size);
    @GET("me/stations") Call<List<Station>> myStations();
    @POST("me/bookings") Call<Booking> createMyBooking(@Body JsonObject request);
    @POST("me/bookings/{id}/cancel") Call<Booking> cancelMyBooking(@Path("id") String id);
}
