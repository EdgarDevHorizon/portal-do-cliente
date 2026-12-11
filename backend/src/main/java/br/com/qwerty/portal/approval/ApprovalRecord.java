package br.com.qwerty.portal.approval;

import java.time.Instant;
import java.util.UUID;

/**
 * Registro imutavel de uma decisao do aprovador designado sobre uma versao.
 * Guarda snapshots (numero da versao, hash do arquivo, nome e e-mail) para continuar
 * legivel e verificavel mesmo se o usuario ou a versao mudarem depois.
 */
public record ApprovalRecord(UUID id, UUID clientId, UUID projectId, UUID deliverableId, UUID versionId,
                             int versionNumber, Decision decision, UUID decidedBy, String decidedByName,
                             String decidedByEmail, Instant decidedAt, String assetSha256, String note,
                             int openCommentsCount, boolean acknowledgedOpenComments, String ip, String userAgent,
                             String idempotencyKey) {
}
