package dev.erd.pulse;
import java.net.URI;
import java.net.http.*;
import java.util.List;
import com.google.gson.JsonParser;
import static java.net.http.HttpResponse.BodyHandlers.ofString;

public class Smoke {
    static final HttpClient client = HttpClient.newHttpClient();
    static final String key = "test-only";
    static String base;
    static String call(int expected, String path, String auth, String method) throws Exception {
        var req = HttpRequest.newBuilder(URI.create(base + path)).method(method,HttpRequest.BodyPublishers.noBody());
        if (auth != null) req.header("Authorization","Bearer " + auth);
        var res = client.send(req.build(), ofString());
        if(res.statusCode()!=expected || (expected!=200 && !res.body().isEmpty())) throw new AssertionError(res);
        return res.body();
    }
    static void check(boolean ok) {if (!ok) throw new AssertionError();}
    public static void main(String[] args) throws Exception {
        AlertSmoke.main(args);
        BotSmoke.main(args);
        Status s = new Status();
        try (var ep = new Endpoint(0, key, s)) {
            base = "http://127.0.0.1:" + ep.port();
            call(401,"/status",null,"GET");
            call(401,"/status","wrong","GET");
            call(405,"/status",key,"POST");
            call(404,"/status?key=abc",key,"GET");
            call(503,"/status",key,"GET");
            s.publish(19.9,20,List.of());
            var empty=JsonParser.parseString(call(200,"/status",key,"GET")).getAsJsonObject();
            check(empty.get("minimum").isJsonNull() && empty.get("online").getAsInt()==0);
            long now=System.nanoTime();
            s.publish(20.0,30,List.of(new Status.Row("Z",new Status.Sample(20.0,19.8,now)),
                new Status.Row("Anna",new Status.Sample(16.45,18.7,now)),
                new Status.Row("Chris",new Status.Sample(5.0,12.7,now-20000000000L)),
                new Status.Row("Ben",null)));
            var d=JsonParser.parseString(call(200,"/status",key,"GET")).getAsJsonObject();
            check(d.get("minimum").getAsDouble()==16.45 && d.get("sampled").getAsInt()==2);
            check(d.get("online").getAsInt()==4 && d.getAsJsonArray("players").get(0).getAsJsonObject().get("name").getAsString().equals("Anna"));
            check(Status.rate(Double.NaN)==null && Status.rate(20.12)==20.0);
            System.out.println("PASS endpoint, auth, empty, sorting, minimum, expired player and missing samples.");
            Thread.sleep(15100);
            var stalled=JsonParser.parseString(call(200,"/status",key,"GET")).getAsJsonObject();
            check(stalled.get("stale").getAsBoolean() && stalled.get("global").isJsonNull() && stalled.get("minimum").isJsonNull());
            System.out.println("PASS stalled global heartbeat.");
        }
    }
}
