package fr.gabinsimond.waterline.core.conquest;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Tout ce qui se règle dans la conquête. Rien de ce fichier n'est tranché : ce sont les valeurs
 * conseillées par le plan, et le fichier de réglages du serveur les remplace.
 *
 * @param seasonWeeks     durée d'une saison
 * @param blockadeMinutes temps à tenir les eaux d'une île pour annoncer la bataille
 * @param battleHour      heure des batailles, dans {@code zone}
 * @param noticeMinutes   préavis minimal entre la fin du blocus et la bataille
 * @param battleMinutes   au-delà, l'île est défendue
 * @param holdSeconds     temps à tenir seul le pied du mât pour gagner la bataille
 * @param truceHours      répit d'une île après une bataille
 * @param freeIsles       îles tenues sans rien livrer
 * @param cratesPerIsle   caisses à livrer par semaine, sur place, à la première île au-delà
 * @param cratesMore      caisses de plus à chacune des suivantes
 * @param dailyYield      doublons qu'une île produit par jour
 * @param yieldDays       jours de production qu'elle garde au plus
 * @param crownFrom       îles à partir desquelles les autres peuvent s'allier contre le meneur
 * @param bounty          prime sur ses navires, pour chaque île à partir de ce nombre
 * @param restHours       heures entre un couronnement et l'ouverture de la saison suivante
 */
public record Rules(int seasonWeeks, int blockadeMinutes, int battleHour, int noticeMinutes,
                    int battleMinutes, int holdSeconds, int truceHours, int freeIsles,
                    int cratesPerIsle, int cratesMore, int dailyYield, int yieldDays, int crownFrom, int bounty,
                    int restHours, ZoneId zone) {

    public static Rules defaults() {
        return new Rules(8, 10, 21, 120, 20, 120, 24, 4, 4, 1, 10, 3, 5, 50,
            24, ZoneId.of("Europe/Paris"));
    }

    /** Le premier soir de bataille qui laisse à chacun le temps de l'apprendre. */
    long nextBattle(long now) {
        return evening(now + Duration.ofMinutes(noticeMinutes).toMillis());
    }

    /** La première heure de bataille à partir de cet instant : une saison y finit, elle aussi. */
    long evening(long earliest) {
        ZonedDateTime from = Instant.ofEpochMilli(earliest).atZone(zone);
        ZonedDateTime battle = from.toLocalDate().atTime(battleHour, 0).atZone(zone);
        if (battle.isBefore(from)) {
            battle = from.toLocalDate().plusDays(1).atTime(battleHour, 0).atZone(zone);
        }
        return battle.toInstant().toEpochMilli();
    }

    /** Le lendemain à la même heure, changement d'heure compris. */
    long dayAfter(long battle) {
        return Instant.ofEpochMilli(battle).atZone(zone).plusDays(1).toInstant().toEpochMilli();
    }
}
