package br.edu.utfpr.td.tsi.assinadordigital.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Habilita as tarefas agendadas (limpeza do armazenamento temporário) e a
 * execução assíncrona (envio de e-mails fora da thread da requisição).
 */
@Configuration
@EnableScheduling
@EnableAsync
public class TarefasConfig {
}
