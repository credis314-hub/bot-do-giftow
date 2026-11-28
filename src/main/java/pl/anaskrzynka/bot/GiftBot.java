package pl.anaskrzynka.bot;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import java.util.HashSet;
import java.util.Locale;
import java.util.regex.Pattern;

public final class GiftBot implements ClientModInitializer {
    private final HashSet<String> seen = new HashSet<>();
    private static final Pattern ID = Pattern.compile("(?iu)ID:\\s*(\\d+)");
    private static final Pattern SENDER = Pattern.compile("(?iu)Nadawca:\\s*([a-z0-9_]{1,16})");
    private static final Pattern MONEY = Pattern.compile("(?iu)Czek pieniężny\\s*[-–]\\s*\\$([0-9]+)");
    private int ticks;
    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (++ticks % 20 != 0 || client.player == null) return;
            if (!(client.currentScreen instanceof HandledScreen<?> screen)) return;
            String title = screen.getTitle().getString().toLowerCase(Locale.ROOT);
            if (!title.equals("gift - odbiór")) return;
            var handler = screen.getScreenHandler();
            for (int i = 0; i < Math.min(54, handler.slots.size()); i++) {
                ItemStack stack = handler.getSlot(i).getStack();
                if (stack.isEmpty() || stack.isOf(Items.BARRIER)) continue;
                var lore = stack.get(DataComponentTypes.LORE);
                if (lore == null) continue;
                StringBuilder description = new StringBuilder();
                for (Text line : lore.lines()) description.append(line.getString()).append('\n');
                var id = ID.matcher(description);
                var sender = SENDER.matcher(description);
                if (!id.find() || !sender.find()) continue;
                String giftId = id.group(1);
                if (!seen.add(giftId)) continue;
                String name = stack.getName().getString();
                var money = MONEY.matcher(name);
                String kind = money.find() ? "czek $" + money.group(1) : name + " x" + stack.getCount();
                String result = "[ANA TEST] ID=" + giftId + " nadawca=" + sender.group(1) + " zawartosc=" + kind;
                client.player.sendMessage(Text.literal(result), false);
                org.slf4j.LoggerFactory.getLogger("anaskrzynka-bot").info(result);
            }
        });
    }
}
