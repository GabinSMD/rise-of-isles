package fr.gabinsimond.waterline.mc.net;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.client.BoardScreen;
import fr.gabinsimond.waterline.mc.client.ContractScreen;
import fr.gabinsimond.waterline.mc.client.CounterScreen;
import fr.gabinsimond.waterline.mc.client.CrewScreen;
import fr.gabinsimond.waterline.mc.client.CrownScreen;
import fr.gabinsimond.waterline.mc.client.GuideClient;
import fr.gabinsimond.waterline.mc.client.LockClient;
import fr.gabinsimond.waterline.mc.client.RankScreen;
import fr.gabinsimond.waterline.mc.client.ReputeClient;
import fr.gabinsimond.waterline.mc.client.ReputeScreen;
import fr.gabinsimond.waterline.mc.client.ShipyardScreen;
import fr.gabinsimond.waterline.mc.client.StaffScreen;
import fr.gabinsimond.waterline.mc.client.SpyglassClient;
import fr.gabinsimond.waterline.mc.client.TalkScreen;
import fr.gabinsimond.waterline.mc.client.WelcomeScreen;
import fr.gabinsimond.waterline.mc.client.chart.ChartScreen;
import fr.gabinsimond.waterline.mc.client.chart.ChartTable;
import fr.gabinsimond.waterline.mc.client.pet.CryCard;
import fr.gabinsimond.waterline.mc.client.season.Breeze;
import fr.gabinsimond.waterline.mc.client.season.Finery;
import fr.gabinsimond.waterline.mc.client.season.Livery;
import fr.gabinsimond.waterline.mc.client.trinket.TrinketClient;
import fr.gabinsimond.waterline.mc.gunnery.CannonFiring;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Le canal entre le client (écrans du port, canon) et le serveur. */
public final class WaterlineNetwork {

    /** À changer dès qu'un message change de forme : client et serveur doivent être d'accord. */
    private static final String PROTOCOL = "30";

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(Waterline.MOD_ID, "main"), () -> PROTOCOL,
        PROTOCOL::equals, PROTOCOL::equals);

    private WaterlineNetwork() {}

    public static void register() {
        CHANNEL.registerMessage(0, BoardView.class, BoardView::write, BoardView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> BoardScreen.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(1, BoardAction.class, BoardAction::write, BoardAction::read,
            (action, context) -> {
                ServerPlayer player = context.get().getSender();
                context.get().enqueueWork(() -> {
                    if (player != null) {
                        action.run(player);
                    }
                });
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(2, CounterView.class, CounterView::write, CounterView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> CounterScreen.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(3, CounterAction.class, CounterAction::write, CounterAction::read,
            (action, context) -> {
                ServerPlayer player = context.get().getSender();
                context.get().enqueueWork(() -> {
                    if (player != null) {
                        action.run(player);
                    }
                });
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(5, CrownView.class, CrownView::write, CrownView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> CrownScreen.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(6, IsleAction.class, IsleAction::write, IsleAction::read,
            (action, context) -> {
                ServerPlayer player = context.get().getSender();
                context.get().enqueueWork(() -> {
                    if (player != null) {
                        action.run(player);
                    }
                });
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(4, GunOrder.class,
            (order, buf) -> buf.writeBoolean(order.trigger()),
            buf -> new GunOrder(buf.readBoolean()),
            (order, context) -> {
                ServerPlayer player = context.get().getSender();
                context.get().enqueueWork(() -> {
                    if (player != null) {
                        CannonFiring.order(player, order.trigger());
                    }
                });
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(7, LinkPass.class,
            (pass, buf) -> buf.writeUtf(pass.secret(), LinkPass.MAX),
            buf -> new LinkPass(buf.readUtf(LinkPass.MAX)),
            (pass, context) -> {
                ServerPlayer player = context.get().getSender();
                context.get().enqueueWork(() -> {
                    if (player != null) {
                        HarbourLink.present(player, pass.secret());
                    }
                });
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(8, ContractView.class, ContractView::write, ContractView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ContractScreen.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(9, ContractAction.class, ContractAction::write, ContractAction::read,
            (action, context) -> {
                ServerPlayer player = context.get().getSender();
                context.get().enqueueWork(() -> {
                    if (player != null) {
                        action.run(player);
                    }
                });
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(10, CrewView.class, CrewView::write, CrewView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> CrewScreen.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(11, CrewAction.class, CrewAction::write, CrewAction::read,
            (action, context) -> {
                ServerPlayer player = context.get().getSender();
                context.get().enqueueWork(() -> {
                    if (player != null) {
                        action.run(player);
                    }
                });
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(12, ChartAsk.class, ChartAsk::write, ChartAsk::read,
            (ask, context) -> {
                ServerPlayer player = context.get().getSender();
                context.get().enqueueWork(() -> {
                    if (player != null) {
                        ask.run(player);
                    }
                });
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(13, ChartView.class, ChartView::write, ChartView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ChartScreen.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(14, ChartSheet.class, ChartSheet::write, ChartSheet::read,
            (sheet, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ChartTable.receive(sheet)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(15, WelcomeView.class, WelcomeView::write, WelcomeView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> WelcomeScreen.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(16, WelcomeAction.class, WelcomeAction::write, WelcomeAction::read,
            (action, context) -> {
                ServerPlayer player = context.get().getSender();
                context.get().enqueueWork(() -> {
                    if (player != null) {
                        action.run(player);
                    }
                });
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(17, StepView.class, StepView::write, StepView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> GuideClient.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(18, RankView.class, RankView::write, RankView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> RankScreen.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(19, RankAction.class, RankAction::write, RankAction::read,
            (action, context) -> {
                ServerPlayer player = context.get().getSender();
                context.get().enqueueWork(() -> {
                    if (player != null) {
                        action.run(player);
                    }
                });
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(20, FineryView.class, FineryView::write, FineryView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> Finery.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(23, LiveryView.class, LiveryView::write, LiveryView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> Livery.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(21, TalkView.class, TalkView::write, TalkView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> TalkScreen.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(22, TalkAction.class, TalkAction::write, TalkAction::read,
            (action, context) -> {
                ServerPlayer player = context.get().getSender();
                context.get().enqueueWork(() -> {
                    if (player != null) {
                        action.run(player);
                    }
                });
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(24, ShipyardView.class, ShipyardView::write, ShipyardView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ShipyardScreen.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(25, ShipyardAction.class, ShipyardAction::write, ShipyardAction::read,
            (action, context) -> {
                ServerPlayer player = context.get().getSender();
                context.get().enqueueWork(() -> {
                    if (player != null) {
                        action.run(player);
                    }
                });
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(26, StaffView.class, StaffView::write, StaffView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> StaffScreen.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(27, StaffAction.class, StaffAction::write, StaffAction::read,
            (action, context) -> {
                ServerPlayer player = context.get().getSender();
                context.get().enqueueWork(() -> {
                    if (player != null) {
                        action.run(player);
                    }
                });
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(40, SightView.class, SightView::write, SightView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> SpyglassClient.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(28, WindView.class, WindView::write, WindView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> Breeze.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(35, LockView.class, LockView::write, LockView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> LockClient.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(29, ReputeView.class, ReputeView::write, ReputeView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ReputeScreen.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(45, CryView.class, CryView::write, CryView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> CryCard.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(30, ReputeMark.class, ReputeMark::write, ReputeMark::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ReputeClient.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(31, TrinketView.class, TrinketView::write, TrinketView::read,
            (view, context) -> {
                context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> TrinketClient.receive(view)));
                context.get().setPacketHandled(true);
            }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void show(ServerPlayer player, ReputeView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void show(ServerPlayer player, ReputeMark mark) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), mark);
    }

    public static void showAround(ServerPlayer player, ReputeMark mark) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), mark);
    }

    public static void show(ServerPlayer player, TrinketView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void showAround(ServerPlayer player, TrinketView view) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), view);
    }

    public static void show(ServerPlayer player, SightView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void show(ServerPlayer player, StaffView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void ask(StaffAction action) {
        CHANNEL.sendToServer(action);
    }

    public static void show(ServerPlayer player, CryView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void show(ServerPlayer player, WindView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void show(ServerPlayer player, LockView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void show(ServerPlayer player, ShipyardView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void ask(ShipyardAction action) {
        CHANNEL.sendToServer(action);
    }

    public static void show(ServerPlayer player, TalkView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void ask(TalkAction action) {
        CHANNEL.sendToServer(action);
    }

    public static void show(ServerPlayer player, RankView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void show(ServerPlayer player, FineryView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void show(ServerPlayer player, LiveryView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    /** À tous : un navire se voit de loin. */
    public static void showAll(LiveryView view) {
        CHANNEL.send(PacketDistributor.ALL.noArg(), view);
    }

    /** À ce joueur et à tous ceux qui le voient. */
    public static void showAround(ServerPlayer player, FineryView view) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), view);
    }

    public static void ask(RankAction action) {
        CHANNEL.sendToServer(action);
    }

    public static void show(ServerPlayer player, WelcomeView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void show(ServerPlayer player, StepView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void ask(WelcomeAction action) {
        CHANNEL.sendToServer(action);
    }

    public static void show(ServerPlayer player, ContractView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void show(ServerPlayer player, CrewView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void ask(ContractAction action) {
        CHANNEL.sendToServer(action);
    }

    public static void ask(CrewAction action) {
        CHANNEL.sendToServer(action);
    }

    /** Le laissez-passer que le launcher a laissé au jeu, pour relier ce joueur à son compte Discord. */
    private record LinkPass(String secret) {
        static final int MAX = 128;
    }

    public static void present(String secret) {
        CHANNEL.sendToServer(new LinkPass(secret));
    }

    public static void show(ServerPlayer player, CrownView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void ask(IsleAction action) {
        CHANNEL.sendToServer(action);
    }

    /**
     * Un geste du canonnier assis, sans rien d'autre : la pièce, la visée et ce qu'il tient, le
     * serveur les connaît déjà.
     *
     * @param trigger vrai pour tirer, faux pour servir la pièce avec l'objet en main
     */
    private record GunOrder(boolean trigger) {}

    public static void orderGun(boolean trigger) {
        CHANNEL.sendToServer(new GunOrder(trigger));
    }

    public static void show(ServerPlayer player, BoardView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void show(ServerPlayer player, CounterView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void ask(BoardAction action) {
        CHANNEL.sendToServer(action);
    }

    public static void ask(CounterAction action) {
        CHANNEL.sendToServer(action);
    }

    public static void show(ServerPlayer player, ChartView view) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), view);
    }

    public static void show(ServerPlayer player, ChartSheet sheet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), sheet);
    }

    public static void ask(ChartAsk ask) {
        CHANNEL.sendToServer(ask);
    }
}
