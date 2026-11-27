import { chamarApi } from '/js/api.js';

const TAMANHO_MINIMO_BUSCA = 3;
const ATRASO_BUSCA_MS = 350;

/**
 * Componente "Gerenciamento de Signatários".
 *
 * Mantém a lista de usuários convidados a assinar e oferece o autocompletar
 * que consulta a Web API de Usuários da UTFPR (GET /api/v1/usuarios/buscar),
 * preenchendo nome, e-mail e o username institucional do convidado.
 */
export function criarGerenciadorSignatarios({ lista, botaoAdicionar, aoMudar }) {
	let contador = 0;

	function notificarMudanca() {
		if (typeof aoMudar === 'function') {
			aoMudar(lista.querySelectorAll('.signatario').length);
		}
	}

	function renumerar() {
		lista.querySelectorAll('.signatario').forEach((linha, indice) => {
			linha.querySelector('.signatario-titulo').textContent = `Signatário ${indice + 1}`;
		});
	}

	function adicionar(dadosIniciais) {
		contador++;
		const linha = document.createElement('div');
		linha.className = 'signatario';

		const cabecalho = document.createElement('div');
		cabecalho.className = 'signatario-cabecalho';

		const titulo = document.createElement('span');
		titulo.className = 'signatario-titulo';
		titulo.textContent = `Signatário ${contador}`;

		const remover = document.createElement('button');
		remover.type = 'button';
		remover.className = 'link-remover';
		remover.textContent = 'Remover';
		remover.addEventListener('click', () => {
			linha.remove();
			renumerar();
			notificarMudanca();
		});

		cabecalho.append(titulo, remover);

		const campos = document.createElement('div');
		campos.className = 'signatario-campos';

		const campoNome = criarCampo('Nome', 'text', 'campo-nome', 'Digite o nome para buscar');
		const campoEmail = criarCampo('E-mail', 'email', 'campo-email', 'nome@utfpr.edu.br');

		const sugestoes = document.createElement('ul');
		sugestoes.className = 'sugestoes';
		sugestoes.hidden = true;
		campoNome.wrapper.appendChild(sugestoes);

		campos.append(campoNome.wrapper, campoEmail.wrapper);
		linha.append(cabecalho, campos);
		lista.appendChild(linha);

		configurarAutocompletar(linha, campoNome.input, campoEmail.input, sugestoes);

		if (dadosIniciais) {
			campoNome.input.value = dadosIniciais.nome || '';
			campoEmail.input.value = dadosIniciais.email || '';
			linha.dataset.username = dadosIniciais.username || '';
		}

		renumerar();
		notificarMudanca();
		campoNome.input.focus();
		return linha;
	}

	function criarCampo(rotulo, tipo, classe, textoDica) {
		const wrapper = document.createElement('div');
		wrapper.className = 'campo-signatario';

		const label = document.createElement('label');
		label.textContent = rotulo + ' ';
		const obrigatorio = document.createElement('span');
		obrigatorio.className = 'obrigatorio';
		obrigatorio.textContent = '*';
		label.appendChild(obrigatorio);

		const input = document.createElement('input');
		input.type = tipo;
		input.className = classe;
		input.placeholder = textoDica;
		input.autocomplete = 'off';
		label.htmlFor = input.id = classe + '-' + contador + '-' + Math.random().toString(36).slice(2, 8);

		wrapper.append(label, input);
		return { wrapper, input };
	}

	function configurarAutocompletar(linha, entradaNome, entradaEmail, sugestoes) {
		let temporizador = null;
		let indiceAtivo = -1;
		let resultados = [];

		function esconder() {
			sugestoes.hidden = true;
			sugestoes.replaceChildren();
			indiceAtivo = -1;
			resultados = [];
		}

		function selecionar(usuario) {
			entradaNome.value = usuario.nome || '';
			entradaEmail.value = usuario.email || '';
			linha.dataset.username = usuario.username || '';
			esconder();
			entradaEmail.focus();
		}

		function desenhar() {
			sugestoes.replaceChildren();
			resultados.forEach((usuario, indice) => {
				const item = document.createElement('li');
				item.className = 'sugestao' + (indice === indiceAtivo ? ' sugestao--ativa' : '');

				const nome = document.createElement('span');
				nome.className = 'sugestao-nome';
				nome.textContent = usuario.nome;

				const detalhe = document.createElement('span');
				detalhe.className = 'sugestao-detalhe';
				detalhe.textContent = [usuario.email, usuario.unidadeOrganizacional].filter(Boolean).join(' • ');

				item.append(nome, detalhe);
				// pointerdown roda antes do blur do campo, preservando o clique.
				item.addEventListener('pointerdown', evento => {
					evento.preventDefault();
					selecionar(usuario);
				});
				sugestoes.appendChild(item);
			});
			sugestoes.hidden = resultados.length === 0;
		}

		async function buscar(termo) {
			try {
				const resposta = await chamarApi('/api/v1/usuarios/buscar?nome=' + encodeURIComponent(termo));
				if (!resposta.ok) {
					esconder();
					return;
				}
				resultados = await resposta.json();
				indiceAtivo = -1;
				desenhar();
			} catch (erro) {
				esconder();
			}
		}

		entradaNome.addEventListener('input', () => {
			// Nome editado manualmente: o username precisa ser resolvido de novo.
			linha.dataset.username = '';
			const termo = entradaNome.value.trim();

			clearTimeout(temporizador);
			if (termo.length < TAMANHO_MINIMO_BUSCA) {
				esconder();
				return;
			}
			temporizador = setTimeout(() => buscar(termo), ATRASO_BUSCA_MS);
		});

		entradaNome.addEventListener('keydown', evento => {
			if (sugestoes.hidden || resultados.length === 0) {
				return;
			}
			if (evento.key === 'ArrowDown') {
				evento.preventDefault();
				indiceAtivo = (indiceAtivo + 1) % resultados.length;
				desenhar();
			} else if (evento.key === 'ArrowUp') {
				evento.preventDefault();
				indiceAtivo = (indiceAtivo - 1 + resultados.length) % resultados.length;
				desenhar();
			} else if (evento.key === 'Enter' && indiceAtivo >= 0) {
				evento.preventDefault();
				selecionar(resultados[indiceAtivo]);
			} else if (evento.key === 'Escape') {
				esconder();
			}
		});

		entradaNome.addEventListener('blur', () => setTimeout(esconder, 150));
	}

	botaoAdicionar.addEventListener('click', () => adicionar());

	return {
		/** Zera a lista e deixa um signatário em branco pronto para preenchimento. */
		reiniciar(dadosIniciais) {
			lista.replaceChildren();
			contador = 0;
			adicionar(dadosIniciais);
		},

		adicionar,

		quantidade() {
			return lista.querySelectorAll('.signatario').length;
		},

		/**
		 * Lê a lista preenchida. Devolve {erro} quando algum campo obrigatório
		 * está vazio ou o mesmo usuário foi informado duas vezes.
		 */
		coletar() {
			const linhas = [...lista.querySelectorAll('.signatario')];
			if (linhas.length === 0) {
				return { erro: 'Adicione ao menos um signatário.' };
			}

			const signatarios = [];
			const vistos = new Set();

			for (const [indice, linha] of linhas.entries()) {
				const nome = linha.querySelector('.campo-nome').value.trim();
				const email = linha.querySelector('.campo-email').value.trim();

				if (!nome) {
					return { erro: `Informe o nome do signatário ${indice + 1}.` };
				}
				if (!email || !email.includes('@')) {
					return { erro: `Informe um e-mail válido para o signatário ${indice + 1}.` };
				}

				const chave = (linha.dataset.username || email).toLowerCase();
				if (vistos.has(chave)) {
					return { erro: `O signatário ${nome} foi informado mais de uma vez.` };
				}
				vistos.add(chave);

				signatarios.push({ username: linha.dataset.username || '', nome, email });
			}

			return { signatarios };
		}
	};
}
