package pl.anaskrzynka.bot;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import org.lwjgl.glfw.GLFW;
import java.util.*;
import java.util.regex.Pattern;
import java.nio.file.*;

public final class GiftBot implements ClientModInitializer {
    private static final Pattern ID=Pattern.compile("(?iu)ID:\\s*(\\d+)");
    private static final Pattern SENDER=Pattern.compile("(?iu)Nadawca:\\s*([a-z0-9_]{1,16})");
    private static final Pattern MONEY=Pattern.compile("(?iu)Czek pieniężny\\s*[-–]\\s*\\$([0-9]+)");
    private static final Pattern CONFIRM=Pattern.compile("(?iu)^Na twoje konto zostało dodane \\$([0-9]+)!$");
    private final Set<String> seen=new HashSet<>();
    private final List<String> history=new ArrayList<>();
    private boolean running=false, auto=false, redeem=false, confirmed=false;
    private int ticks, next, deadline, before, hotbar=-1;
    private long dollars, items;
    private String status="STOP", stage="idle";
    private Gift pending;
    private Path journal;
    private GiftSync sync;
    private record Gift(String id,String sender,String name,int count,long money,int slot) {}
    @Override public void onInitializeClient(){
        var key=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.ana.panel",InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_F8,"category.ana"));
        journal=net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("ana-gifts.log");
        sync=new GiftSync(journal.getParent());
        try { if(Files.exists(journal)) for(String line:Files.readAllLines(journal)) seen.add(line.split("\\t",2)[0]); } catch(Exception e){ status="Blad dziennika"; }
        ClientReceiveMessageEvents.GAME.register((message,overlay)->{ if(stage.equals("redeem") && pending!=null){var m=CONFIRM.matcher(message.getString().trim()); if(m.matches() && m.group(1).equals(Long.toString(pending.money))) confirmed=true;} });
        ClientTickEvents.END_CLIENT_TICK.register(c->{while(key.wasPressed()) c.setScreen(new Panel()); tick(c);});
    }
    private void log(String s){history.add(0,s);if(history.size()>30)history.remove(30);org.slf4j.LoggerFactory.getLogger("anaskrzynka-bot").info(s);}
    private void stop(String s){running=false;status=s;stage="idle";pending=null;log(s);}
    private boolean save(Gift g,String state){try{Files.writeString(journal,g.id+"\t"+state+"\t"+g.sender+"\t"+g.name+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);seen.add(g.id);return true;}catch(Exception e){stop("Blad zapisu - STOP");return false;}}
    private Gift parse(ItemStack s,int slot){if(s.isEmpty()||s.isOf(Items.BARRIER))return null;var lore=s.get(DataComponentTypes.LORE);if(lore==null)return null;StringBuilder b=new StringBuilder();for(Text t:lore.lines())b.append(t.getString()).append('\n');var id=ID.matcher(b);var sender=SENDER.matcher(b);if(!id.find()||!sender.find())return null;String name=s.getName().getString();if(name.toLowerCase(Locale.ROOT).contains("shulker"))return null;var m=MONEY.matcher(name);long amount=0;try{if(m.find())amount=Long.parseLong(m.group(1));else if(name.toLowerCase(Locale.ROOT).contains("czek"))return null;}catch(Exception e){return null;}return new Gift(id.group(1),sender.group(1),name,s.getCount(),amount,slot);}
    private int count(MinecraftClient c,String name){int n=0;for(int i=0;i<36;i++){var s=c.player.getInventory().getStack(i);if(!s.isEmpty()&&s.getName().getString().equals(name))n+=s.getCount();}return n;}
    private void tick(MinecraftClient c){ticks++;sync.tick();if(!running)return;if(c.player==null||c.interactionManager==null){stop("Rozlaczono - STOP");return;}if(!c.player.getName().getString().equalsIgnoreCase("fiege2024")){stop("Wymagane konto fiege2024");return;}if(c.currentScreen instanceof Panel)return;if(ticks<next)return;next=ticks+10;
        if(!stage.equals("idle")&&ticks>deadline){stop("Brak potwierdzenia - sprawdz recznie");return;}
        if(stage.equals("claim")){if(count(c,pending.name)<before+pending.count)return;if(pending.money>0&&redeem){c.player.closeHandledScreen();stage="prepare";deadline=ticks+100;return;}finish();return;}
        if(stage.equals("prepare")){if(c.currentScreen!=null)return;hotbar=-1;for(int i=0;i<9;i++){var s=c.player.getInventory().getStack(i);if(s.getName().getString().equals(pending.name)){hotbar=i;break;}}if(hotbar<0){stop("Czek poza hotbarem - realizuj recznie");return;}c.player.getInventory().selectedSlot=hotbar;stage="use";return;}
        if(stage.equals("use")){confirmed=false;stage="redeem";deadline=ticks+100;c.interactionManager.interactItem(c.player,Hand.MAIN_HAND);return;}
        if(stage.equals("redeem")){if(confirmed&&count(c,pending.name)<before+pending.count)finish();return;}
        if(c.currentScreen==null){c.player.networkHandler.sendChatCommand("gift");next=ticks+100;return;}
        if(!(c.currentScreen instanceof HandledScreen<?> screen))return;String title=screen.getTitle().getString().toLowerCase(Locale.ROOT);var h=screen.getScreenHandler();
        if(title.equals("gift")&&h.slots.size()>=36&&h.getSlot(13).getStack().isOf(Items.CHEST)){c.interactionManager.clickSlot(h.syncId,13,0,SlotActionType.PICKUP,c.player);return;}
        if(!title.equals("gift - odbiór"))return;
        for(int i=0;i<Math.min(54,h.slots.size());i++){Gift g=parse(h.getSlot(i).getStack(),i);if(g==null||seen.contains(g.id))continue;status=g.sender+": "+g.name;if(!auto){if(history.stream().noneMatch(s->s.startsWith(g.id+" ")))log(g.id+" "+status);continue;}if(g.money>0&&(!redeem||g.count!=1||count(c,g.name)!=0)){stop("Czek wymaga pustego stosu i realizacji");return;}if(!save(g,"PENDING"))return;pending=g;confirmed=false;before=count(c,g.name);stage="claim";deadline=ticks+120;c.interactionManager.clickSlot(h.syncId,i,0,SlotActionType.PICKUP,c.player);return;}
        c.player.closeHandledScreen();next=ticks+200;
    }
    private void finish(){Gift g=pending;if(g.money>0&&!confirmed){stop("Czek niepotwierdzony");return;}try{sync.enqueue(g.id,g.sender,g.name,g.count,g.money);}catch(Exception e){stop("Blad kolejki - sprawdz recznie");return;}if(!save(g,"RECEIVED"))return;if(g.money>0&&confirmed)dollars+=g.money;else if(g.money==0)items+=g.count;log(g.id+" "+g.sender+" "+g.name+" ODEBRANO");pending=null;confirmed=false;stage="idle";status="Aktywny";}
    private final class Panel extends Screen {
        Panel(){super(Text.literal("ANASKRZYNKA BOT"));}
        @Override protected void init(){int x=width/2-110,y=height/2-65;addDrawableChild(ButtonWidget.builder(Text.literal(running?"STOP":"START"),b->{if(running)stop("STOP");else{running=true;status="Aktywny";}close();}).dimensions(x,y,220,20).build());addDrawableChild(ButtonWidget.builder(Text.literal("Odbior: "+(auto?"ON":"OFF")),b->{if(!running){auto=!auto;b.setMessage(Text.literal("Odbior: "+(auto?"ON":"OFF")));}}).dimensions(x,y+24,220,20).build());addDrawableChild(ButtonWidget.builder(Text.literal("Realizacja: "+(redeem?"ON":"OFF")),b->{if(!running){redeem=!redeem;b.setMessage(Text.literal("Realizacja: "+(redeem?"ON":"OFF")));}}).dimensions(x,y+48,220,20).build());}
        @Override public void render(DrawContext d,int mx,int my,float delta){d.fill(0,0,width,height,0xF010091B);d.drawCenteredTextWithShadow(textRenderer,"ANASKRZYNKA BOT v0.3",width/2,height/2-100,0xC084FC);d.drawCenteredTextWithShadow(textRenderer,status+" | $"+dollars+" | Itemy: "+items+" | API: "+sync.status,width/2,height/2-83,0xFFFFFF);super.render(d,mx,my,delta);int y=height/2+12;for(String s:history.stream().limit(5).toList()){d.drawCenteredTextWithShadow(textRenderer,s,width/2,y,0xDDCCFF);y+=12;}}
        @Override public boolean shouldPause(){return false;}
    }
}
