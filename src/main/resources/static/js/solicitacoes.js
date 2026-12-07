import { baixarBlob, chamarApi, lerMensagemErro, nomeArquivoDaResposta } from '/js/api.js';
import { criarEditorPosicao } from '/js/preview.js';
import { criarGerenciadorSignatarios } from '/js/signatarios.js';

const INTERVALO_ATUALIZACAO_MS = 60000;

/**
 * Telas de múltiplas assinaturas: criação da solicitação, painel de
 * notificações (documentos aguardando a assinatura do usuário) e
 * acompanhamento das solicitações criadas.
 */
export function iniciarSolicitacoes({ irParaAba, aoAtualizar = () => {} }) {
	// --- Aba "Solicitar assinaturas" -------------------------------------
	const arquivoSolicitacao = document.getElementById('arquivoSolicitacao');
	const tituloSolicitacao = document.getElementById('tituloSolicitacao');
	const mensagemSolicitacao = document.getElementById('mensagemSolicitacao');
	const listaSignatarios = document.getElementById('listaSignatarios');
	const btnAdicionarSignatario = document.getElementById('btnAdicionarSignatario');
	const btnSalvarSignatarios = document.getElementById('btnSalvarSignatarios');
	const btnCancelarSolicitacao = document.getElementById('btnCancelarSolicitacao');
	const resultadoSolicitacao = document.getElementById('resultadoSolicitacao');

	// --- Aba "Pendentes" --------------------------------------------------
	const listaPendentes = document.getElementById('listaPendentes');
	const resultadoPendentes = document.getElementById('resultadoPendentes');
	const areaAssinaturaPendente = document.getElementById('areaAssinaturaPendente');
	const tituloPendente = document.getElementById('tituloPendente');
	const btnVoltarPendentes = document.getElementById('btnVoltarPendentes');
	const btnConfirmarAssinaturaPendente = document.getElementById('btnConfirmarAssinaturaPendente');

	// --- Aba "Minhas solicitações" ---------------------------------------
	const listaMinhas = document.getElementById('listaMinhas');
	const resultadoMinhas = document.getElementById('resultadoMinhas');

	// --- Notificações -----------------------------------------------------
	const badgeNotificacoes = document.getElementById('badgeNotificacoes');
	const contadorPendentes = document.getElementById('contadorPendentes');

	const gerenciador = criarGerenciadorSignatarios({ lista: listaSignatarios, botaoAdicionar: btnAdicionarSignatario });
	gerenciador.reiniciar();

	const editorPendente = criarEditorPosicao({
		area: document.getElementById('areaPreviewPendente'),
		container: document.getElementById('previewContainerPendente'),
		canvas: document.getElementById('previewCanvasPendente'),
		etiqueta: document.getElementById('etiquetaPendente'),
		alca: document.getElementById('alcaPendente'),
		indicador: document.getElementById('indicadorPaginaPendente'),
		botaoAnterior: document.getElementById('botaoPaginaAnteriorPendente'),
		botaoProxima: document.getElementById('botaoProximaPaginaPendente')
	});

	let solicitacaoEmAssinatura = null;

	// ----------------------------------------------------------------------
	// Mensagens
	// ----------------------------------------------------------------------

	function mostrarMensagem(area, classe, ...textos) {
		area.className = 'resultado-area ' + classe;
		area.replaceChildren(...textos.map(texto => {
			const linha = document.createElement('div');
			linha.className = 'info-item';
			linha.textContent = texto;
			return linha;
		}));
		area.style.display = 'block';
	}

	function limparMensagem(area) {
		area.style.display = 'none';
		area.replaceChildren();
	}

	// ----------------------------------------------------------------------
	// Criação da solicitação
	// ----------------------------------------------------------------------

	function limparFormularioSolicitacao() {
		arquivoSolicitacao.value = '';
		tituloSolicitacao.value = '';
		mensagemSolicitacao.value = '';
		gerenciador.reiniciar();
		limparMensagem(resultadoSolicitacao);
	}

	btnCancelarSolicitacao.addEventListener('click', limparFormularioSolicitacao);

	btnSalvarSignatarios.addEventListener('click', async () => {
		limparMensagem(resultadoSolicitacao);

		const arquivo = arquivoSolicitacao.files[0];
		if (!arquivo) {
			mostrarMensagem(resultadoSolicitacao, 'erro', '❌ Selecione o arquivo PDF que será assinado.');
			return;
		}

		const coletado = gerenciador.coletar();
		if (coletado.erro) {
			mostrarMensagem(resultadoSolicitacao, 'erro', '❌ ' + coletado.erro);
			return;
		}

		btnSalvarSignatarios.disabled = true;
		const textoOriginal = btnSalvarSignatarios.textContent;
		btnSalvarSignatarios.textContent = 'Enviando...';

		try {
			const dados = new FormData();
			dados.append('arquivo', arquivo);
			dados.append('signatarios', JSON.stringify({
				titulo: tituloSolicitacao.value.trim(),
				mensagem: mensagemSolicitacao.value.trim(),
				signatarios: coletado.signatarios
			}));

			const resposta = await chamarApi('/api/v1/solicitacoes', { method: 'POST', body: dados });
			if (!resposta.ok) {
				mostrarMensagem(resultadoSolicitacao, 'erro',
					'❌ ' + await lerMensagemErro(resposta, 'Não foi possível criar a solicitação.'));
				return;
			}

			const solicitacao = await resposta.json();
			limparFormularioSolicitacao();
			mostrarMensagem(resultadoSolicitacao, 'sucesso',
				`✅ Solicitação criada: ${solicitacao.totalSignatarios} signatário(s) foram convidados a assinar.`,
				'O documento ficará guardado no servidor até que todos assinem.',
				'Acompanhe o andamento em "Minhas solicitações".');

			await Promise.all([atualizarPendentes(), carregarMinhas()]);
		} catch (erro) {
			mostrarMensagem(resultadoSolicitacao, 'erro', '❌ Não foi possível conectar ao servidor.');
		} finally {
			btnSalvarSignatarios.disabled = false;
			btnSalvarSignatarios.textContent = textoOriginal;
		}
	});

	// ----------------------------------------------------------------------
	// Cartões de documento
	// ----------------------------------------------------------------------

	function criarSelo(solicitacao) {
		const selo = document.createElement('span');
		const concluida = solicitacao.status === 'CONCLUIDA';
		selo.className = 'selo ' + (concluida ? 'selo--concluido' : 'selo--pendente');
		selo.textContent = concluida
			? 'Concluído'
			: `${solicitacao.totalAssinados} de ${solicitacao.totalSignatarios} assinatura(s)`;
		return selo;
	}

	function criarListaSignatarios(solicitacao) {
		const lista = document.createElement('ul');
		lista.className = 'signatarios-status';

		solicitacao.signatarios.forEach(signatario => {
			const item = document.createElement('li');

			const ponto = document.createElement('span');
			const assinou = signatario.status === 'ASSINADO';
			ponto.className = 'ponto ' + (assinou ? 'ponto--assinado' : 'ponto--pendente');
			ponto.title = signatario.statusDescricao;

			const nome = document.createElement('span');
			nome.className = 'signatario-nome';
			nome.textContent = signatario.nome;

			const detalhe = document.createElement('span');
			detalhe.className = 'signatario-detalhe';
			detalhe.textContent = assinou ? `assinou em ${signatario.assinadoEm}` : 'pendente';

			item.append(ponto, nome, detalhe);
			lista.appendChild(item);
		});

		return lista;
	}

	function criarCartao(solicitacao, acoes) {
		const cartao = document.createElement('article');
		cartao.className = 'documento';

		const cabecalho = document.createElement('header');
		cabecalho.className = 'documento-cabecalho';

		const textos = document.createElement('div');
		const titulo = document.createElement('strong');
		titulo.textContent = solicitacao.titulo || solicitacao.nomeArquivo;

		const detalhe = document.createElement('small');
		detalhe.className = 'documento-detalhe';
		detalhe.textContent = `${solicitacao.nomeArquivo} • enviado por ${solicitacao.solicitanteNome} em ${solicitacao.criadoEm}`;

		textos.append(titulo, document.createElement('br'), detalhe);
		cabecalho.append(textos, criarSelo(solicitacao));
		cartao.appendChild(cabecalho);

		if (solicitacao.mensagem) {
			const mensagem = document.createElement('p');
			mensagem.className = 'documento-mensagem';
			mensagem.textContent = '“' + solicitacao.mensagem + '”';
			cartao.appendChild(mensagem);
		}

		cartao.appendChild(criarListaSignatarios(solicitacao));

		if (acoes.length > 0) {
			const barra = document.createElement('div');
			barra.className = 'documento-acoes';
			acoes.forEach(acao => {
				const botao = document.createElement('button');
				botao.type = 'button';
				botao.className = acao.classe || 'botao-secundario';
				botao.textContent = acao.rotulo;
				botao.addEventListener('click', () => acao.aoClicar(botao));
				barra.appendChild(botao);
			});
			cartao.appendChild(barra);
		}

		return cartao;
	}

	function mostrarVazio(area, texto) {
		const aviso = document.createElement('p');
		aviso.className = 'lista-vazia';
		aviso.textContent = texto;
		area.replaceChildren(aviso);
	}

	// ----------------------------------------------------------------------
	// Painel de notificações (pendentes)
	// ----------------------------------------------------------------------

	function atualizarContadores(quantidade) {
		const texto = quantidade > 99 ? '99+' : String(quantidade);
		badgeNotificacoes.textContent = texto;
		badgeNotificacoes.hidden = quantidade === 0;
		contadorPendentes.textContent = texto;
		contadorPendentes.hidden = quantidade === 0;
	}

	async function atualizarPendentes() {
		try {
			const resposta = await chamarApi('/api/v1/solicitacoes/pendentes');
			if (!resposta.ok) {
				return;
			}

			const pendentes = await resposta.json();
			atualizarContadores(pendentes.length);
			aoAtualizar({ pendentes });

			if (pendentes.length === 0) {
				mostrarVazio(listaPendentes, 'Nenhum documento aguardando a sua assinatura.');
				return;
			}

			listaPendentes.replaceChildren(...pendentes.map(solicitacao => criarCartao(solicitacao, [{
				rotulo: 'Assinar documento',
				classe: 'botao-destaque',
				aoClicar: () => abrirAssinatura(solicitacao)
			}])));
		} catch (erro) {
			// Falha de rede: mantém a lista anterior na tela.
		}
	}

	async function abrirAssinatura(solicitacao) {
		limparMensagem(resultadoPendentes);
		solicitacaoEmAssinatura = solicitacao;

		tituloPendente.textContent = `Assinando: ${solicitacao.titulo || solicitacao.nomeArquivo}`;
		listaPendentes.hidden = true;
		areaAssinaturaPendente.hidden = false;
		editorPendente.limpar();

		try {
			const resposta = await chamarApi(`/api/v1/solicitacoes/${encodeURIComponent(solicitacao.id)}/arquivo`);
			if (!resposta.ok) {
				mostrarMensagem(resultadoPendentes, 'erro',
					'❌ ' + await lerMensagemErro(resposta, 'Não foi possível carregar o documento.'));
				return;
			}
			const bytes = await resposta.arrayBuffer();
			await editorPendente.carregar(bytes);
		} catch (erro) {
			mostrarMensagem(resultadoPendentes, 'erro', '❌ Não foi possível carregar a prévia do documento.');
		}
	}

	function fecharAssinatura() {
		solicitacaoEmAssinatura = null;
		areaAssinaturaPendente.hidden = true;
		listaPendentes.hidden = false;
		editorPendente.limpar();
	}

	btnVoltarPendentes.addEventListener('click', () => {
		fecharAssinatura();
		limparMensagem(resultadoPendentes);
	});

	btnConfirmarAssinaturaPendente.addEventListener('click', async () => {
		if (!solicitacaoEmAssinatura) {
			return;
		}

		const id = solicitacaoEmAssinatura.id;
		btnConfirmarAssinaturaPendente.disabled = true;
		const textoOriginal = btnConfirmarAssinaturaPendente.textContent;
		btnConfirmarAssinaturaPendente.textContent = 'Assinando...';

		try {
			const corpo = new URLSearchParams();
			editorPendente.anexarPosicao(corpo);

			const resposta = await chamarApi(`/api/v1/solicitacoes/${encodeURIComponent(id)}/assinar`, {
				method: 'POST',
				body: corpo
			});

			if (!resposta.ok) {
				mostrarMensagem(resultadoPendentes, 'erro',
					'❌ ' + await lerMensagemErro(resposta, 'Não foi possível registrar a sua assinatura.'));
				return;
			}

			const solicitacao = await resposta.json();
			fecharAssinatura();

			if (solicitacao.status === 'CONCLUIDA') {
				mostrarMensagem(resultadoPendentes, 'sucesso',
					'✅ Documento assinado! Todas as assinaturas foram coletadas.',
					'Os participantes foram notificados e o documento já pode ser baixado.');
			} else {
				const faltam = solicitacao.totalSignatarios - solicitacao.totalAssinados;
				mostrarMensagem(resultadoPendentes, 'sucesso',
					'✅ Documento assinado com sucesso!',
					`Ainda faltam ${faltam} assinatura(s) para concluir o documento.`);
			}

			await Promise.all([atualizarPendentes(), carregarMinhas()]);
		} catch (erro) {
			mostrarMensagem(resultadoPendentes, 'erro', '❌ Não foi possível conectar ao servidor.');
		} finally {
			btnConfirmarAssinaturaPendente.disabled = false;
			btnConfirmarAssinaturaPendente.textContent = textoOriginal;
		}
	});

	// ----------------------------------------------------------------------
	// Minhas solicitações
	// ----------------------------------------------------------------------

	async function baixarDocumento(solicitacao) {
		try {
			const resposta = await chamarApi(`/api/v1/solicitacoes/${encodeURIComponent(solicitacao.id)}/download`);
			if (!resposta.ok) {
				mostrarMensagem(resultadoMinhas, 'erro',
					'❌ ' + await lerMensagemErro(resposta, 'Não foi possível baixar o documento.'));
				return;
			}
			const blob = await resposta.blob();
			baixarBlob(blob, nomeArquivoDaResposta(resposta, 'documento_assinado.pdf'));
			mostrarMensagem(resultadoMinhas, 'sucesso', '✅ Download iniciado.');
		} catch (erro) {
			mostrarMensagem(resultadoMinhas, 'erro', '❌ Não foi possível conectar ao servidor.');
		}
	}

	async function removerSolicitacao(solicitacao, concluida) {
		const pergunta = concluida
			? 'Remover este documento do servidor? O arquivo assinado não ficará mais disponível para download.'
			: 'Cancelar esta solicitação? O documento será apagado do servidor e os signatários serão avisados.';
		if (!window.confirm(pergunta)) {
			return;
		}

		try {
			const resposta = await chamarApi(
				`/api/v1/solicitacoes/${encodeURIComponent(solicitacao.id)}?concluida=${concluida}`,
				{ method: 'DELETE' });

			if (!resposta.ok) {
				mostrarMensagem(resultadoMinhas, 'erro',
					'❌ ' + await lerMensagemErro(resposta, 'Não foi possível remover a solicitação.'));
				return;
			}

			mostrarMensagem(resultadoMinhas, 'sucesso',
				concluida ? '✅ Documento removido do servidor.' : '✅ Solicitação cancelada.');
			await Promise.all([atualizarPendentes(), carregarMinhas()]);
		} catch (erro) {
			mostrarMensagem(resultadoMinhas, 'erro', '❌ Não foi possível conectar ao servidor.');
		}
	}

	async function carregarMinhas() {
		try {
			const resposta = await chamarApi('/api/v1/solicitacoes/minhas');
			if (!resposta.ok) {
				return;
			}

			const solicitacoes = await resposta.json();
			aoAtualizar({ minhas: solicitacoes });
			if (solicitacoes.length === 0) {
				mostrarVazio(listaMinhas, 'Você ainda não criou solicitações de assinatura.');
				return;
			}

			listaMinhas.replaceChildren(...solicitacoes.map(solicitacao => {
				const concluida = solicitacao.status === 'CONCLUIDA';
				const acoes = [];

				if (concluida) {
					acoes.push({
						rotulo: 'Baixar documento assinado',
						classe: 'botao-destaque',
						aoClicar: () => baixarDocumento(solicitacao)
					});
					acoes.push({
						rotulo: 'Remover do servidor',
						classe: 'botao-neutro',
						aoClicar: () => removerSolicitacao(solicitacao, true)
					});
				} else {
					if (solicitacao.aguardaMinhaAssinatura) {
						acoes.push({
							rotulo: 'Assinar documento',
							classe: 'botao-destaque',
							aoClicar: () => {
								irParaAba('painelPendentes');
								abrirAssinatura(solicitacao);
							}
						});
					}
					acoes.push({
						rotulo: 'Cancelar solicitação',
						classe: 'botao-neutro',
						aoClicar: () => removerSolicitacao(solicitacao, false)
					});
				}

				return criarCartao(solicitacao, acoes);
			}));
		} catch (erro) {
			// Falha de rede: mantém a lista anterior na tela.
		}
	}

	// ----------------------------------------------------------------------
	// Inicialização
	// ----------------------------------------------------------------------

	atualizarPendentes();
	carregarMinhas();
	setInterval(atualizarPendentes, INTERVALO_ATUALIZACAO_MS);

	return { atualizarPendentes, carregarMinhas, abrirAssinatura };
}
