/**
 * Funções compartilhadas de acesso à API.
 *
 * Centraliza o envio do token CSRF e o tratamento de sessão expirada, usados
 * por todas as telas (assinatura individual, solicitações e notificações).
 */

export function lerCookie(nome) {
	const prefixo = nome + '=';
	const cookie = document.cookie.split('; ').find(item => item.startsWith(prefixo));
	return cookie ? decodeURIComponent(cookie.substring(prefixo.length)) : null;
}

export async function chamarApi(url, opcoes = {}) {
	const headers = new Headers(opcoes.headers || {});
	const token = lerCookie('XSRF-TOKEN');
	if (token) {
		headers.set('X-XSRF-TOKEN', token);
	}

	const resposta = await fetch(url, { ...opcoes, headers });
	if (resposta.status === 401) {
		window.location.replace('/login.html?expirada');
		throw new Error('Sessão expirada');
	}
	return resposta;
}

export async function lerMensagemErro(resposta, mensagemPadrao) {
	const contentType = resposta.headers.get('Content-Type') || '';
	if (contentType.includes('application/json')) {
		try {
			const erro = await resposta.json();
			return erro.mensagem || mensagemPadrao;
		} catch (falha) {
			return mensagemPadrao;
		}
	}
	return mensagemPadrao;
}

/** Dispara o download de um blob já recebido da API. */
export function baixarBlob(blob, nomeArquivo) {
	const url = window.URL.createObjectURL(blob);
	const link = document.createElement('a');
	link.href = url;
	link.download = nomeArquivo;
	document.body.appendChild(link);
	link.click();
	link.remove();
	window.URL.revokeObjectURL(url);
}

/** Extrai o nome do arquivo do cabeçalho Content-Disposition. */
export function nomeArquivoDaResposta(resposta, padrao) {
	const disposition = resposta.headers.get('Content-Disposition') || '';
	const correspondencia = disposition.match(/filename="?([^";]+)"?/);
	return correspondencia ? correspondencia[1] : padrao;
}
