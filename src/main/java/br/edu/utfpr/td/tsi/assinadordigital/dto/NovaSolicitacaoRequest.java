package br.edu.utfpr.td.tsi.assinadordigital.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Conteúdo do campo {@code signatarios} enviado ao criar uma solicitação. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record NovaSolicitacaoRequest(String titulo, String mensagem, List<SignatarioRequest> signatarios) {
}
