package br.edu.utfpr.td.tsi.assinadordigital.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Signatário informado pela tela de "Gerenciamento de Signatários".
 *
 * <p>
 * O {@code username} é preenchido pelo autocompletar; quando o usuário digita o
 * nome e o e-mail manualmente (sem escolher na lista), ele pode vir vazio e o
 * servidor tenta resolvê-lo pela Web API de Usuários da UTFPR.
 * </p>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SignatarioRequest(String username, String nome, String email) {
}
