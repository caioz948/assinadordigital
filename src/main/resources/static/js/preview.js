import * as pdfjsLib from '/vendor/pdfjs/pdf.min.mjs';

pdfjsLib.GlobalWorkerOptions.workerSrc = '/vendor/pdfjs/pdf.worker.min.mjs';

const LARGURA_MAXIMA_CANVAS = 560;
const MARGEM_PADRAO_PT = 24;
const LARGURA_ETIQUETA_MAXIMA_PT = 200;
const ALTURA_ETIQUETA_MAXIMA_PT = 80;
const LARGURA_ETIQUETA_MINIMA_PX = 60;
const ALTURA_ETIQUETA_MINIMA_PX = 30;

/**
 * Editor visual de posicionamento da etiqueta de assinatura.
 *
 * Renderiza a página do PDF com PDF.js e permite arrastar/redimensionar a
 * etiqueta sobre ela. É usado tanto na assinatura individual quanto na
 * assinatura de um documento recebido por convite - por isso virou um
 * componente reutilizável, criado uma vez para cada área da tela.
 */
export function criarEditorPosicao(elementos) {
	const { area, container, canvas, etiqueta, alca, indicador, botaoAnterior, botaoProxima } = elementos;

	let pdfDocument = null;
	let paginaAtual = 1;
	let escalaRenderizacao = 1;
	let larguraPaginaPt = 0;
	let alturaPaginaPt = 0;
	let disponivel = false;

	async function carregar(dados) {
		try {
			pdfDocument = await pdfjsLib.getDocument({ data: dados }).promise;
			paginaAtual = pdfDocument.numPages;

			area.hidden = false;
			disponivel = true;

			await renderizarPagina(paginaAtual);
			return true;
		} catch (erro) {
			limpar();
			return false;
		}
	}

	function limpar() {
		area.hidden = true;
		disponivel = false;
		pdfDocument = null;
	}

	async function renderizarPagina(numero) {
		const pagina = await pdfDocument.getPage(numero);
		const viewportBase = pagina.getViewport({ scale: 1 });
		larguraPaginaPt = viewportBase.width;
		alturaPaginaPt = viewportBase.height;

		escalaRenderizacao = Math.min(LARGURA_MAXIMA_CANVAS / larguraPaginaPt, 1.5);
		const viewport = pagina.getViewport({ scale: escalaRenderizacao });

		canvas.width = viewport.width;
		canvas.height = viewport.height;
		const contexto = canvas.getContext('2d');
		await pagina.render({ canvasContext: contexto, viewport }).promise;

		posicionarEtiquetaPadrao();
		atualizarNavegacao();
	}

	function posicionarEtiquetaPadrao() {
		const larguraBoxPt = Math.min(LARGURA_ETIQUETA_MAXIMA_PT, larguraPaginaPt * 0.5);
		const alturaBoxPt = Math.min(ALTURA_ETIQUETA_MAXIMA_PT, alturaPaginaPt * 0.25);
		const xPt = larguraPaginaPt - larguraBoxPt - MARGEM_PADRAO_PT;
		const yPt = MARGEM_PADRAO_PT;

		etiqueta.style.width = (larguraBoxPt * escalaRenderizacao) + 'px';
		etiqueta.style.height = (alturaBoxPt * escalaRenderizacao) + 'px';
		etiqueta.style.left = (xPt * escalaRenderizacao) + 'px';
		etiqueta.style.top = ((alturaPaginaPt - yPt - alturaBoxPt) * escalaRenderizacao) + 'px';
	}

	function atualizarNavegacao() {
		indicador.textContent = `Página ${paginaAtual} de ${pdfDocument.numPages}`;
		botaoAnterior.disabled = paginaAtual <= 1;
		botaoProxima.disabled = paginaAtual >= pdfDocument.numPages;
	}

	botaoAnterior.addEventListener('click', () => {
		if (pdfDocument && paginaAtual > 1) {
			paginaAtual--;
			renderizarPagina(paginaAtual);
		}
	});

	botaoProxima.addEventListener('click', () => {
		if (pdfDocument && paginaAtual < pdfDocument.numPages) {
			paginaAtual++;
			renderizarPagina(paginaAtual);
		}
	});

	function iniciarArraste(evento) {
		if (evento.target === alca) {
			return;
		}
		evento.preventDefault();

		const retanguloContainer = container.getBoundingClientRect();
		const retanguloEtiqueta = etiqueta.getBoundingClientRect();
		const deslocamentoX = evento.clientX - retanguloEtiqueta.left;
		const deslocamentoY = evento.clientY - retanguloEtiqueta.top;

		function mover(eventoMovimento) {
			const larguraPx = retanguloEtiqueta.width;
			const alturaPx = retanguloEtiqueta.height;
			let esquerdaPx = eventoMovimento.clientX - retanguloContainer.left - deslocamentoX;
			let topoPx = eventoMovimento.clientY - retanguloContainer.top - deslocamentoY;

			esquerdaPx = Math.max(0, Math.min(esquerdaPx, canvas.width - larguraPx));
			topoPx = Math.max(0, Math.min(topoPx, canvas.height - alturaPx));

			etiqueta.style.left = esquerdaPx + 'px';
			etiqueta.style.top = topoPx + 'px';
		}

		function pararMovimento() {
			document.removeEventListener('pointermove', mover);
			document.removeEventListener('pointerup', pararMovimento);
		}

		document.addEventListener('pointermove', mover);
		document.addEventListener('pointerup', pararMovimento);
	}

	function iniciarRedimensionamento(evento) {
		evento.preventDefault();
		evento.stopPropagation();

		const retanguloContainer = container.getBoundingClientRect();
		const retanguloEtiqueta = etiqueta.getBoundingClientRect();
		const esquerdaPx = retanguloEtiqueta.left - retanguloContainer.left;
		const topoPx = retanguloEtiqueta.top - retanguloContainer.top;

		function redimensionar(eventoMovimento) {
			let novaLarguraPx = eventoMovimento.clientX - retanguloContainer.left - esquerdaPx;
			let novaAlturaPx = eventoMovimento.clientY - retanguloContainer.top - topoPx;

			novaLarguraPx = Math.max(LARGURA_ETIQUETA_MINIMA_PX, Math.min(novaLarguraPx, canvas.width - esquerdaPx));
			novaAlturaPx = Math.max(ALTURA_ETIQUETA_MINIMA_PX, Math.min(novaAlturaPx, canvas.height - topoPx));

			etiqueta.style.width = novaLarguraPx + 'px';
			etiqueta.style.height = novaAlturaPx + 'px';
		}

		function pararRedimensionamento() {
			document.removeEventListener('pointermove', redimensionar);
			document.removeEventListener('pointerup', pararRedimensionamento);
		}

		document.addEventListener('pointermove', redimensionar);
		document.addEventListener('pointerup', pararRedimensionamento);
	}

	etiqueta.addEventListener('pointerdown', iniciarArraste);
	alca.addEventListener('pointerdown', iniciarRedimensionamento);

	/** Converte a etiqueta na tela para coordenadas em pontos do PDF. */
	function posicaoEscolhida() {
		const esquerdaPx = parseFloat(etiqueta.style.left);
		const topoPx = parseFloat(etiqueta.style.top);
		const larguraPx = parseFloat(etiqueta.style.width);
		const alturaPx = parseFloat(etiqueta.style.height);

		const xPt = esquerdaPx / escalaRenderizacao;
		const larguraPt = larguraPx / escalaRenderizacao;
		const alturaPt = alturaPx / escalaRenderizacao;
		const yPt = alturaPaginaPt - (topoPx / escalaRenderizacao) - alturaPt;

		return { pagina: paginaAtual, x: xPt, y: yPt, width: larguraPt, height: alturaPt };
	}

	/** Acrescenta a posição escolhida ao FormData, quando houver prévia. */
	function anexarPosicao(formData) {
		if (!disponivel) {
			return;
		}
		const posicao = posicaoEscolhida();
		formData.append('pagina', posicao.pagina);
		formData.append('x', posicao.x);
		formData.append('y', posicao.y);
		formData.append('width', posicao.width);
		formData.append('height', posicao.height);
	}

	return {
		carregar,
		limpar,
		anexarPosicao,
		posicaoEscolhida,
		estaDisponivel: () => disponivel
	};
}
