package fr.gabinsimond.waterline.mc.hands;

import fr.gabinsimond.waterline.core.crew.Duty;
import fr.gabinsimond.waterline.core.crew.Muster;
import fr.gabinsimond.waterline.core.folk.Attire;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;

/**
 * Un marin engagé, tel que le registre le connaît. Son corps, {@link Shipmate}, naît quand son navire est en vue et
 * s'efface avec lui.
 */
public final class Hand {

    final UUID id;
    final String name;
    final Duty duty;
    final Attire attire;
    float health;

    Hand(UUID id, String name, Duty duty, Attire attire, float health) {
        this.id = id;
        this.name = name;
        this.duty = duty;
        this.attire = attire;
        this.health = health;
    }

    static Hand of(Muster.Recruit recruit) {
        return new Hand(UUID.randomUUID(), recruit.name(), recruit.duty(), recruit.attire(), Shipmate.health(recruit.duty()));
    }

    public UUID id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String trade() {
        return duty.title(attire.woman());
    }

    /** « Yann Brise-Lame, gabier ». */
    public String title() {
        return name + ", " + trade();
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("id", id);
        tag.putString("nom", name);
        tag.putString("metier", duty.id());
        tag.putString("allure", attire.id());
        tag.putFloat("vie", health);
        return tag;
    }

    static Hand load(CompoundTag tag) {
        Duty duty = Duty.byId(tag.getString("metier")).orElse(Duty.GABIER);
        return new Hand(tag.getUUID("id"), tag.getString("nom"), duty,
            Attire.byId(tag.getString("allure")).orElse(new Attire(duty.garb(), false, 0)), tag.getFloat("vie"));
    }
}
