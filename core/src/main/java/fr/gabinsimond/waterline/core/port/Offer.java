package fr.gabinsimond.waterline.core.port;

/**
 * Un contrat affiché, pas encore accepté.
 *
 * @param to       où livrer ; le port qui affiche, pour une épave
 * @param quantity lettres ou caisses
 * @param reward   doublons versés à la fin
 * @param minutes  durée annoncée, à titre d'indication
 */
public record Offer(ContractKind kind, String title, Harbour from, Harbour to,
                    int quantity, int reward, int minutes) {}
