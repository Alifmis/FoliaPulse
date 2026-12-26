package dev.erd.pulse;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.net.*;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import com.sun.net.httpserver.HttpServer;
import com.google.gson.JsonParser;

public class AlertSmoke {
    static long t(int second) {return TimeUnit.SECONDS.toNanos(second);}
    static Alerts.Frame frame(int sec, Double global, Double local) {
        return new Alerts.Frame(new Alerts.Pulse(global, t(sec)), List.of(new Alerts.Pulse(local,t(sec))), false);
    }
    static void check(boolean ok){if(!ok) throw new AssertionError();}
    public static void main(String[] args) throws Exception {
        var a = new Alerts(10,19,15,30);
        for(int i=-40;i<0;i++) check(a.step(t(i),frame(i,10.,10.))==null);
        for(int i=0;i<15;i++) check(a.step(t(i),frame(i,20.,9.))==null);
        check(a.step(t(15),frame(15,20.,10.))==null);
        for(int i=16;i<31;i++) check(a.step(t(i),frame(i,20.,9.99))==null);
        var msg=a.step(t(31),frame(31,20.,9.99));
        check(msg.body().contains("9.99") && msg.body().contains("10.00") && msg.body().contains("区域"));
        for(int i=32;i<60;i++) check(a.step(t(i),frame(i,20.,8.))==null);
        for(int i=60;i<89;i++) check(a.step(t(i),frame(i,20.,20.))==null);
        check(a.step(t(89),frame(89,20.,null))==null);
        for(int i=90;i<120;i++) check(a.step(t(i),frame(i,19.,19.))==null);
        check(a.step(t(120),frame(120,19.,19.)).title().contains("恢复"));
        var idle = new Alerts.Frame(new Alerts.Pulse(1.,0),List.of(),false);
        check(a.step(t(121),idle)==null && a.step(t(200),idle)==null);
        check(a.step(t(201),frame(201,20.,20.))==null);
        check(a.step(t(221),frame(201,20.,20.)).title().contains("停滞"));
        check(a.step(t(222),idle)==null);
        for(int i=223;i<238;i++) check(a.step(t(i),frame(i,9.,20.))==null);
        check(a.step(t(238),frame(238,9.,20.)).body().contains("全局"));
        check(a.step(t(239),idle)==null);
        check(a.step(t(240),frame(240,20.,20.))==null);
        check(a.step(t(260),new Alerts.Frame(new Alerts.Pulse(20.,t(260)),
            List.of(new Alerts.Pulse(20.,t(240))),false)).title().contains("停滞"));
        System.out.println("PASS thresholds, hysteresis, missing data, deduplication, recovery, idle, stalled heartbeat, global and regional TPS.");
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var received=new AtomicReference<String>();
        server.createContext("/push", ex->{
            try(ex){
                if(ex.getRequestMethod().equals("POST") && ex.getRequestURI().getRawQuery()==null)
                    received.set(new String(ex.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
                var out = (ex.getRequestURI().getPath().endsWith("fail") ? "{\"code\":400}" : "{\"code\":200}").getBytes();
                ex.sendResponseHeaders(200,out.length);
                ex.getResponseBody().write(out);
            }
        });
        server.start();
        try(var client=HttpClient.newHttpClient()){
            String url="http://127.0.0.1:"+server.getAddress().getPort()+"/push";
            check(BarkAlerts.post(client,URI.create(url),"local-fake-key",msg));
            var json=JsonParser.parseString(received.get()).getAsJsonObject();
            check(json.size()==4 && json.get("device_key").getAsString().equals("local-fake-key")
                && json.get("title").getAsString().equals(msg.title()) && json.get("body").getAsString().equals(msg.body()));
            check(!BarkAlerts.post(client,URI.create(url+"/fail"),"local-fake-key",msg));
            System.out.println("PASS local mock Bark POST, UTF-8 message and rejection handling.");
        } finally {server.stop(0);}
    }
}
