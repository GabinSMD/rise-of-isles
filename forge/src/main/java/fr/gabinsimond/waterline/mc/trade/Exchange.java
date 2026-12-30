package fr.gabinsimond.waterline.mc.trade;

import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.core.trade.Fair;
import fr.gabinsimond.waterline.core.trade.Market;
import fr.gabinsimond.waterline.core.trade.MarketNews;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.sea.Calls;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Les prix des deux ports à l'instant présent, et ce qu'on en dit en mer. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Exchange {

    private static final int CHECK_EVERY = 100;

    private final Market market;
    private final MarketLedger ledger;
    private final Fair fair;
    private final long now;

    /** Fin de la dernière nouvelle connue. Au démarrage, celle en cours n'est pas annoncée de nouveau. */
    private static long lastEnd;

    private Exchange(MinecraftServer server) {
        now = server.overworld().getGameTime();
        fair = Calls.fair(server).orElse(null);
        market = new Market(TradeSettings.rules(), server.overworld().getSeed(), now, fair);
        ledger = MarketLedger.of(server);
    }

    public static Exchange of(MinecraftServer server) {
        return new Exchange(server);
    }

    // ------------------------------------------------------------------ prix

    double glut(Harbour port, Commodity commodity) {
        return ledger.glut(port, commodity, market, now);
    }

    /** La prochaine caisse. */
    public int price(Harbour port, Commodity commodity) {
        return market.price(port, commodity, glut(port, commodity));
    }

    int total(Harbour port, Commodity commodity, int count) {
        return market.total(port, commodity, glut(port, commodity), count);
    }

    void trade(Harbour port, Commodity commodity, int count) {
        ledger.trade(port, commodity, count, market, now);
    }

    int trend(Harbour port, Commodity commodity) {
        return market.trend(port, commodity);
    }

    // ------------------------------------------------------------------ nouvelles

    public Optional<MarketNews> news() {
        return market.news();
    }

    /** La nouvelle et le temps qu'elle a encore, ou vide. */
    String newsLine() {
        return news().map(one -> one.text() + " Encore " + one.minutesLeft(now) + " min.").orElse("");
    }

    /** Le billet cloué au comptoir : trois ou quatre lignes étroites, pas plus. */
    String note() {
        return fair != null ? fair.title() : news().map(one -> one.title() + " (" + one.minutesLeft(now) + " min)").orElse("");
    }

    /** Les six marchandises d'un coup d'œil, où qu'on soit. */
    public List<Component> bulletin() {
        List<Component> lines = new ArrayList<>();
        for (Harbour port : Harbour.values()) {
            MutableComponent line = Component.literal("De " + port.title() + " à " + port.other().title() + " : ")
                .withStyle(ChatFormatting.GOLD);
            String between = "";
            for (Commodity one : Commodity.values()) {
                if (Market.sells(port, one)) {
                    line.append(Component.literal(between + one.title() + " " + price(port, one) + " → "
                        + price(port.other(), one)).withStyle(ChatFormatting.WHITE));
                    between = ", ";
                }
            }
            lines.add(line);
        }
        if (fair != null) {
            lines.add(Component.literal(fair.title() + ", payée bien plus cher.").withStyle(ChatFormatting.YELLOW));
        }
        if (!newsLine().isEmpty()) {
            lines.add(Component.literal(newsLine()).withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }

    @SubscribeEvent
    public static void onStart(ServerStartingEvent event) {
        lastEnd = 0;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent event) {
        MinecraftServer server = event.getServer();
        if (event.phase != TickEvent.Phase.END || server.getTickCount() % CHECK_EVERY != 0) {
            return;
        }
        Exchange exchange = of(server);
        MarketNews news = exchange.news().orElse(null);
        if (news == null || news.ends() == lastEnd) {
            return;
        }
        boolean first = lastEnd == 0;
        lastEnd = news.ends();
        if (!first && TradeSettings.TOLD.get()) {
            server.getPlayerList().broadcastSystemMessage(Component.literal("Commerce : ")
                .withStyle(ChatFormatting.GOLD)
                .append(Component.literal(exchange.newsLine()).withStyle(ChatFormatting.WHITE)), false);
        }
    }
}
