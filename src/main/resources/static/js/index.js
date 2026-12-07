import { baixarBlob, chamarApi, lerMensagemErro, nomeArquivoDaResposta } from '/js/api.js';
import { criarEditorPosicao } from '/js/preview.js';
import { iniciarSolicitacoes } from '/js/solicitacoes.js';

const containerEl = document.getElementById('container');
const form = document.getElementById('uploadForm');
const arquivoInput = document.getElementById('arquivo');
const btnCarregarAssinar = document.getElementById('btnCarregarAssinar');
const divResultado = document.getElementById('resultado');

const arquivoVerificacao = document.getElementById('arquivoVerificacao');
const btnVerificarAssinatura = document.getElementById('btnVerificarAssinatura');
const divResultadoVerificacao = document.getElementById('resultadoVerificacao');

const areaAssinatura = document.getElementById('areaAssinatura');
const btnAssinar = document.getElementById('btnAssinar');

const usuarioLogadoEl = document.getElementById('usuarioLogado');
const usuarioPapelEl = document.getElementById('usuarioPapel');
const avatarUsuarioEl = document.getElementById('avatarUsuario');
const btnSair = document.getElementById('btnSair');
const btnNotificacoes = document.getElementById('btnNotificacoes');

let arquivoValidado = null;

const editor = criarEditorPosicao({
	area: document.getElementById('areaPreview'),
	container: document.getElementById('previewContainer'),
	canvas: document.getElementById('previewCanvas'),
	etiqueta: document.getElementById('etiquetaArrastavel'),
	alca: document.getElementById('alcaRedimensionar'),
	indicador: document.getElementById('indicadorPagina'),
	botaoAnterior: document.getElementById('botaoPaginaAnterior'),
	botaoProxima: document.getElementById('botaoProximaPagina')
});

// ---------------------------------------------------------------------------
// Navegação pela barra lateral
// ---------------------------------------------------------------------------

const abas = [...document.querySelectorAll('#abas .aba')];
const paineis = [...document.querySelectorAll('.painel')];
const trilhaAtualEl = document.getElementById('trilhaAtual');

function irParaAba(idPainel) {
	abas.forEach(aba => {
		const ativa = aba.dataset.painel === idPainel;
		aba.classList.toggle('aba--ativa', ativa);
		if (ativa) {
			aba.setAttribute('aria-current', 'page');
			trilhaAtualEl.textContent = aba.dataset.titulo;
			document.title = aba.dataset.titulo + ' - Assinador Digital UTFPR';
		} else {
			aba.removeAttribute('aria-current');
		}
	});
	paineis.forEach(painel => {
		painel.hidden = painel.id !== idPainel;
	});
	window.scrollTo(0, 0);
}

/** Abre um painel e recarrega os dados que ele exibe. */
function abrirPainel(idPainel) {
	irParaAba(idPainel);
	if (idPainel === 'painelPendentes') {
		solicitacoes.atualizarPendentes();
	} else if (idPainel === 'painelMinhas') {
		solicitacoes.carregarMinhas();
	} else if (idPainel === 'painelInicio') {
		solicitacoes.atualizarPendentes();
		solicitacoes.carregarMinhas();
	}
}

abas.forEach(aba => aba.addEventListener('click', () => abrirPainel(aba.dataset.painel)));

// Botões e atalhos do conteúdo que levam a outro painel (data-ir="idPainel")
document.querySelectorAll('[data-ir]').forEach(botao => {
	botao.addEventListener('click', () => abrirPainel(botao.dataset.ir));
});

// ---------------------------------------------------------------------------
// Início: resumo das solicitações
// ---------------------------------------------------------------------------

const statPendentes = document.getElementById('statPendentes');
const statAndamento = document.getElementById('statAndamento');
const statConcluidas = document.getElementById('statConcluidas');
const resumoPendentes = document.getElementById('resumoPendentes');
const MAXIMO_RESUMO = 3;

function criarIcone(nome) {
	const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
	svg.setAttribute('class', 'icone');
	svg.setAttribute('aria-hidden', 'true');
	const uso = document.createElementNS('http://www.w3.org/2000/svg', 'use');
	uso.setAttribute('href', '#i-' + nome);
	svg.appendChild(uso);
	return svg;
}

function renderizarResumoPendentes(pendentes) {
	statPendentes.textContent = pendentes.length;

	if (pendentes.length === 0) {
		const vazio = document.createElement('div');
		vazio.className = 'resumo-vazio';
		const titulo = document.createElement('strong');
		titulo.textContent = 'Nenhuma assinatura pendente';
		const texto = document.createElement('span');
		texto.textContent = 'Não há documentos aguardando a sua assinatura.';
		vazio.append(criarIcone('concluido'), titulo, texto);
		resumoPendentes.replaceChildren(vazio);
		return;
	}

	resumoPendentes.replaceChildren(...pendentes.slice(0, MAXIMO_RESUMO).map(solicitacao => {
		const item = document.createElement('div');
		item.className = 'resumo-item';

		const textos = document.createElement('div');
		textos.className = 'resumo-item-texto';
		const titulo = document.createElement('strong');
		titulo.textContent = solicitacao.titulo || solicitacao.nomeArquivo;
		titulo.title = titulo.textContent;
		const detalhe = document.createElement('small');
		detalhe.textContent = `Enviado por ${solicitacao.solicitanteNome} em ${solicitacao.criadoEm}`;
		textos.append(titulo, detalhe);

		const botao = document.createElement('button');
		botao.type = 'button';
		botao.className = 'botao-destaque';
		botao.textContent = 'Assinar';
		botao.addEventListener('click', () => {
			irParaAba('painelPendentes');
			solicitacoes.abrirAssinatura(solicitacao);
		});

		item.append(criarIcone('documento'), textos, botao);
		return item;
	}));
}

function renderizarResumoMinhas(minhas) {
	const concluidas = minhas.filter(solicitacao => solicitacao.status === 'CONCLUIDA').length;
	statConcluidas.textContent = concluidas;
	statAndamento.textContent = minhas.length - concluidas;
}

function atualizarResumo({ pendentes, minhas }) {
	if (pendentes) {
		renderizarResumoPendentes(pendentes);
	}
	if (minhas) {
		renderizarResumoMinhas(minhas);
	}
}

const solicitacoes = iniciarSolicitacoes({ irParaAba, aoAtualizar: atualizarResumo });

btnNotificacoes.addEventListener('click', () => abrirPainel('painelPendentes'));

// Destino vindo da tela de login (atalho "Validar assinatura")
if (window.location.hash === '#verificar') {
	irParaAba('painelVerificar');
	history.replaceState(null, '', window.location.pathname);
}

// ---------------------------------------------------------------------------
// Barra do usuário
// ---------------------------------------------------------------------------

function criarLinha(rotulo, valor) {
	const linha = document.createElement('div');
	linha.className = 'info-item';
	const forte = document.createElement('strong');
	forte.textContent = rotulo;
	linha.appendChild(forte);
	if (valor !== null && valor !== undefined) {
		linha.append(' ' + valor);
	}
	return linha;
}

function mostrarResultadoEm(area, classe, ...linhas) {
	area.className = area === divResultado ? classe : 'resultado-area ' + classe;
	area.replaceChildren(...linhas);
	area.style.display = 'block';
}

function mostrarResultado(classe, ...linhas) {
	mostrarResultadoEm(divResultado, classe, ...linhas);
}

function mostrarVerificacao(classe, ...linhas) {
	mostrarResultadoEm(divResultadoVerificacao, classe, ...linhas);
}

function esconderResultado() {
	divResultado.style.display = 'none';
	divResultado.replaceChildren();
}

function mostrarErro(mensagem) {
	mostrarResultado('erro', criarLinha('❌ Erro:', mensagem));
}

async function carregarUsuarioLogado() {
	try {
		const resposta = await chamarApi('/api/v1/usuarios/logado');
		if (!resposta.ok) {
			return;
		}
		const usuario = await resposta.json();
		const nome = usuario.nome || usuario.username;
		usuarioLogadoEl.textContent = nome;
		usuarioLogadoEl.title = [usuario.email, usuario.papel, usuario.unidadeOrganizacional]
			.filter(Boolean).join(' • ');
		usuarioPapelEl.textContent = usuario.papel || usuario.unidadeOrganizacional || '';
		avatarUsuarioEl.textContent = iniciais(nome);
	} catch (erro) {
	}
}

btnSair.addEventListener('click', async () => {
	btnSair.disabled = true;
	try {
		await chamarApi('/logout', { method: 'POST' });
	} finally {
		window.location.replace('/login.html?sair');
	}
});

function iniciais(nome) {
	const partes = (nome || '').trim().split(/\s+/).filter(Boolean);
	if (partes.length === 0) {
		return '?';
	}
	const primeira = partes[0][0];
	const ultima = partes.length > 1 ? partes[partes.length - 1][0] : '';
	return (primeira + ultima).toUpperCase();
}

carregarUsuarioLogado();

// ---------------------------------------------------------------------------
// Assinatura individual (fluxo das sprints anteriores)
// ---------------------------------------------------------------------------

function limparAssinatura() {
	arquivoValidado = null;
	areaAssinatura.hidden = true;
	containerEl.classList.remove('container--com-preview');
	editor.limpar();
}

arquivoInput.addEventListener('change', () => {
	esconderResultado();
	limparAssinatura();
});

// Ação 1: carregar/validar o PDF e preparar o posicionamento da etiqueta
btnCarregarAssinar.addEventListener('click', async () => {
	const arquivo = arquivoInput.files[0];
	if (!arquivo) {
		mostrarErro('Por favor, selecione um arquivo PDF.');
		return;
	}

	limparAssinatura();
	esconderResultado();
	btnCarregarAssinar.disabled = true;
	btnCarregarAssinar.textContent = 'Processando...';

	try {
		const formData = new FormData();
		formData.append('arquivo', arquivo);

		const resposta = await chamarApi('/api/v1/documentos/upload', {
			method: 'POST',
			body: formData
		});

		if (!resposta.ok) {
			mostrarErro(await lerMensagemErro(resposta, 'Não foi possível processar o arquivo.'));
			return;
		}

		const dados = await resposta.json();
		mostrarResultado('sucesso',
			criarLinha('✅ ' + dados.mensagem),
			document.createElement('br'),
			criarLinha('Nome:', dados.nomeArquivo),
			criarLinha('Tipo:', dados.tipoConteudo),
			criarLinha('Tamanho:', (dados.tamanhoBytes / 1024).toFixed(2) + ' KB'),
			criarLinha('Páginas:', dados.quantidadePaginas)
		);

		arquivoValidado = arquivo;
		areaAssinatura.hidden = false;

		const bytes = await arquivo.arrayBuffer();
		const carregou = await editor.carregar(bytes);
		containerEl.classList.toggle('container--com-preview', carregou);
	} catch (erro) {
		mostrarResultado('erro', criarLinha('❌ Erro de Conexão:', 'Não foi possível conectar ao servidor.'));
	} finally {
		btnCarregarAssinar.disabled = false;
		btnCarregarAssinar.textContent = 'Assinar PDF';
	}
});

// Ação 2: verificar as assinaturas já existentes em um PDF
arquivoVerificacao.addEventListener('change', () => {
	divResultadoVerificacao.style.display = 'none';
	divResultadoVerificacao.replaceChildren();
});

btnVerificarAssinatura.addEventListener('click', async () => {
	const arquivo = arquivoVerificacao.files[0];
	if (!arquivo) {
		mostrarVerificacao('erro', criarLinha('❌ Erro:', 'Por favor, selecione um arquivo PDF para verificar.'));
		return;
	}

	divResultadoVerificacao.style.display = 'none';
	btnVerificarAssinatura.disabled = true;
	btnVerificarAssinatura.textContent = 'Verificando...';

	try {
		const formData = new FormData();
		formData.append('arquivo', arquivo);

		const resposta = await chamarApi('/api/v1/documentos/verificar', {
			method: 'POST',
			body: formData
		});

		if (!resposta.ok) {
			mostrarVerificacao('erro', criarLinha('❌ Erro:', await lerMensagemErro(resposta, 'Não foi possível verificar as assinaturas do arquivo.')));
			return;
		}

		const assinaturas = await resposta.json();

		if (!assinaturas || assinaturas.length === 0) {
			mostrarVerificacao('erro',
				criarLinha('⚠️ Atenção:', 'Este documento NÃO possui nenhuma assinatura digital.'),
				document.createElement('br'),
				criarLinha('Detalhe:', 'O arquivo enviado não contém blocos de assinatura válidos.')
			);
			return;
		}

		// Monta o relatório com todas as assinaturas encontradas no PDF
		const elementosResultado = [criarLinha('🔍 Relatório de Verificação de Assinaturas:')];
		elementosResultado.push(document.createElement('br'));

		let todasValidas = true;

		assinaturas.forEach((sig, index) => {
			const statusTexto = sig.valido ? 'VÁLIDA (Íntegra)' : 'INVÁLIDA (Modificado ou Corrompido)';
			if (!sig.valido) todasValidas = false;

			elementosResultado.push(criarLinha(`Assinatura #${index + 1}:`, ''));
			elementosResultado.push(criarLinha(' • Signatário:', sig.nomeSignatario));
			elementosResultado.push(criarLinha(' • Data:', sig.dataAssinatura));
			elementosResultado.push(criarLinha(' • Razão:', sig.razao || 'Não informada'));
			elementosResultado.push(criarLinha(' • Status:', statusTexto));
			elementosResultado.push(document.createElement('br'));
		});

		if (todasValidas) {
			mostrarVerificacao('sucesso', ...elementosResultado);
		} else {
			mostrarVerificacao('erro',
				criarLinha('❌ Alerta de Integridade:', 'O documento foi modificado após ser assinado ou contém assinaturas corrompidas!'),
				document.createElement('br'),
				...elementosResultado
			);
		}

	} catch (erro) {
		mostrarVerificacao('erro', criarLinha('❌ Erro de Conexão:', 'Não foi possível conectar ao servidor para verificação.'));
	} finally {
		btnVerificarAssinatura.disabled = false;
		btnVerificarAssinatura.textContent = 'Verificar Assinatura';
	}
});

// Ação 3: assinar o PDF carregado
btnAssinar.addEventListener('click', async () => {
	if (!arquivoValidado) {
		return;
	}

	btnAssinar.disabled = true;
	const textoOriginalBotao = btnAssinar.textContent;
	btnAssinar.textContent = 'Assinando...';

	try {
		const dadosFormulario = new FormData();
		dadosFormulario.append('arquivo', arquivoValidado);
		editor.anexarPosicao(dadosFormulario);

		const resposta = await chamarApi('/api/v1/assinaturas', {
			method: 'POST',
			body: dadosFormulario
		});

		if (!resposta.ok) {
			mostrarErro(await lerMensagemErro(resposta, 'Não foi possível realizar a assinatura digital.'));
			return;
		}

		const blob = await resposta.blob();
		const nomeArquivoSaida = nomeArquivoDaResposta(resposta, 'documento_assinado.pdf');
		baixarBlob(blob, nomeArquivoSaida);

		form.reset();
		limparAssinatura();
		mostrarResultado('sucesso', criarLinha('✅ PDF assinado com sucesso!', 'Download de ' + nomeArquivoSaida + ' iniciado.'));
	} catch (erro) {
		mostrarResultado('erro', criarLinha('❌ Erro de Conexão:', 'Não foi possível conectar ao servidor.'));
	} finally {
		btnAssinar.textContent = textoOriginalBotao;
		btnAssinar.disabled = false;
	}
});
