package dev.erd.pulse;

import java.util.List;
import java.util.Collection;
import com.google.gson.JsonParser;

public class BotSmoke {
    record Fake(String name) {}
    public static class Manager {
        List<Fake> online = List.of();
        public Collection<Fake> getBots() {return online;}
    }
    public static class Host {
        final Manager m = new Manager();
        public Manager getBotManager() {return m;}
    }
    static void check(boolean b) {if (!b) throw new AssertionError();}
    public static void main(String[] args) throws Exception {
        var h = new Host();
        var roster = new BotRoster<>(Host.class,h,Fake.class);
        check(roster.snapshot().isEmpty());
        Fake bot = new Fake("iron");
        h.m.online = List.of(bot,bot);
        var before = roster.snapshot();
        check(before.size()==1 && before.contains(new BotRoster.Ref<>(bot)));
        Fake replacement = new Fake("iron");
        h.m.online = List.of(replacement);
        check(!roster.snapshot().contains(new BotRoster.Ref<>(bot)));
        check(roster.snapshot().contains(new BotRoster.Ref<>(replacement)));
        h.m.online = List.of();
        check(roster.snapshot().isEmpty());
        try { new BotRoster<>(Object.class,h,Fake.class); throw new AssertionError(); }
        catch (NoSuchMethodException expected) {}
        var status = new Status();
        var slow = new Status.Row("iron",new Status.Sample(8.0,13.0,System.nanoTime()),true);
        var human = new Status.Row("Steve",new Status.Sample(20.,20.,System.nanoTime()));
        status.publish(20.,100,List.of(human,slow));
        var report=JsonParser.parseString(status.json()).getAsJsonObject();
        check(report.get("minimum").getAsDouble()==8.0 && report.get("humans").getAsInt()==1
            && report.get("bots").getAsInt()==1 && report.get("online").getAsInt()==2);
        status.publish(20.,100,List.of(slow, new Status.Row("小明",null), human,
            new Status.Row("aLex",null), new Status.Row("Alpha",null,true)));
        var mixed=JsonParser.parseString(status.json()).getAsJsonObject();
        var names=mixed.getAsJsonArray("players").asList().stream()
            .map(e->e.getAsJsonObject().get("name").getAsString()).toList();
        check(names.equals(List.of("aLex","Steve","小明","[假人] Alpha","[假人] iron")));
        check(mixed.get("minimum").getAsDouble()==8.0 && mixed.get("sampled").getAsInt()==2);
        System.out.println("PASS human-first API order, alphabetical groups, missing samples, bot minimum.");
        status.publish(20.,100,List.of(slow));
        var alone=JsonParser.parseString(status.json()).getAsJsonObject();
        check(alone.get("humans").getAsInt()==0 && alone.get("online").getAsInt()==1);
        var row=alone.getAsJsonArray("players").get(0).getAsJsonObject();
        check(row.get("bot").getAsBoolean() && row.get("name").getAsString().equals("[假人] iron"));
        var alerts = new Alerts(10,19,15,30);
        for(int i=0;i<=16;i++) {
            long time=i*1000000000L;
            var frame=new Alerts.Frame(new Alerts.Pulse(20.,time),
                List.of(new Alerts.Pulse(slow.sample().tps(),time)),false);
            check((alerts.step(time,frame)!=null)==(i==15));
        }
        System.out.println("PASS simulated Leaves roster, duplicate, replacement, removal, missing API, mixed/solo bots and solo TPS alarm.");
    }
}
