import { baixarBlob, chamarApi, lerMensagemErro, nomeArquivoDaResposta } from '/js/api.js';
import { criarEditorPosicao } from '/js/preview.js';
import { iniciarSolicitacoes } from '/js/solicitacoes.js';

const containerEl = document.getElementById('container');
const form = document.getElementById('uploadForm');
const arquivoInput = document.getElementById('arquivo');
const btnCarregarAssinar = document.getElementById('btnCarregarAssinar');
const btnVerificarAssinatura = document.getElementById('btnVerificarAssinatura');
const divResultado = document.getElementById('resultado');

const areaAssinatura = document.getElementById('areaAssinatura');
const btnAssinar = document.getElementById('btnAssinar');

const usuarioLogadoEl = document.getElementById('usuarioLogado');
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
// Navegação entre as abas
// ---------------------------------------------------------------------------

const abas = [...document.querySelectorAll('#abas .aba')];
const paineis = [...document.querySelectorAll('.painel')];

function irParaAba(idPainel) {
	abas.forEach(aba => aba.classList.toggle('aba--ativa', aba.dataset.painel === idPainel));
	paineis.forEach(painel => {
		painel.hidden = painel.id !== idPainel;
	});
}

abas.forEach(aba => aba.addEventListener('click', () => {
	irParaAba(aba.dataset.painel);
	if (aba.dataset.painel === 'painelPendentes') {
		solicitacoes.atualizarPendentes();
	} else if (aba.dataset.painel === 'painelMinhas') {
		solicitacoes.carregarMinhas();
	}
}));

const solicitacoes = iniciarSolicitacoes({ irParaAba });

btnNotificacoes.addEventListener('click', () => {
	irParaAba('painelPendentes');
	solicitacoes.atualizarPendentes();
});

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

function mostrarResultado(classe, ...linhas) {
	divResultado.className = classe;
	divResultado.replaceChildren(...linhas);
	divResultado.style.display = 'block';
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
		usuarioLogadoEl.textContent = '👤 ' + (usuario.nome || usuario.username);
		usuarioLogadoEl.title = [usuario.email, usuario.papel, usuario.unidadeOrganizacional]
			.filter(Boolean).join(' • ');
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
btnVerificarAssinatura.addEventListener('click', async () => {
	const arquivo = arquivoInput.files[0];
	if (!arquivo) {
		mostrarErro('Por favor, selecione um arquivo PDF para verificar.');
		return;
	}

	limparAssinatura();
	esconderResultado();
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
			mostrarErro(await lerMensagemErro(resposta, 'Não foi possível verificar as assinaturas do arquivo.'));
			return;
		}

		const assinaturas = await resposta.json();

		if (!assinaturas || assinaturas.length === 0) {
			mostrarResultado('erro',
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
			mostrarResultado('sucesso', ...elementosResultado);
		} else {
			mostrarResultado('erro',
				criarLinha('❌ Alerta de Integridade:', 'O documento foi modificado após ser assinado ou contém assinaturas corrompidas!'),
				document.createElement('br'),
				...elementosResultado
			);
		}

	} catch (erro) {
		mostrarResultado('erro', criarLinha('❌ Erro de Conexão:', 'Não foi possível conectar ao servidor para verificação.'));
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
