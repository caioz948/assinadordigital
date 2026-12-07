const form = document.getElementById('loginForm');
const usernameInput = document.getElementById('username');
const passwordInput = document.getElementById('password');
const btnEntrar = document.getElementById('btnEntrar');
const divMensagem = document.getElementById('mensagem');

function lerCookie(nome) {
	const prefixo = nome + '=';
	const cookie = document.cookie.split('; ').find(item => item.startsWith(prefixo));
	return cookie ? decodeURIComponent(cookie.substring(prefixo.length)) : null;
}

function mostrarMensagem(texto, classe = '') {
	divMensagem.className = 'mensagem ' + classe;
	divMensagem.textContent = texto;
	divMensagem.hidden = false;
}

// "Validar assinatura": a verificação exige login, então o atalho guarda o
// destino no fragmento (#verificar) e o repassa à página principal após entrar.
const avisoValidar = document.getElementById('avisoValidar');

function atualizarAvisoValidar() {
	avisoValidar.hidden = window.location.hash !== '#verificar';
	if (!avisoValidar.hidden) {
		usernameInput.focus();
	}
}

window.addEventListener('hashchange', atualizarAvisoValidar);
atualizarAvisoValidar();

const parametros = new URLSearchParams(window.location.search);
if (parametros.has('sair')) {
	mostrarMensagem('Você saiu do sistema.', 'info');
} else if (parametros.has('expirada')) {
	mostrarMensagem('Sua sessão expirou. Faça login novamente.');
}

form.addEventListener('submit', async (evento) => {
	evento.preventDefault();

	const username = usernameInput.value.trim();
	const password = passwordInput.value;
	if (!username || !password) {
		mostrarMensagem('Informe usuário e senha.');
		return;
	}

	btnEntrar.disabled = true;
	btnEntrar.textContent = 'Entrando...';
	divMensagem.hidden = true;

	try {
		const resposta = await fetch('/login', {
			method: 'POST',
			headers: {
				'Content-Type': 'application/x-www-form-urlencoded',
				'X-XSRF-TOKEN': lerCookie('XSRF-TOKEN') || ''
			},
			body: new URLSearchParams({ username, password })
		});

		const dados = await resposta.json().catch(() => ({}));
		if (!resposta.ok) {
			mostrarMensagem(dados.mensagem || 'Não foi possível realizar o login.');
			passwordInput.value = '';
			passwordInput.focus();
			return;
		}

		const destino = window.location.hash === '#verificar' ? '#verificar' : '';
		window.location.replace((dados.redirecionar || '/') + destino);
	} catch (erro) {
		mostrarMensagem('Não foi possível conectar ao servidor.');
	} finally {
		btnEntrar.disabled = false;
		btnEntrar.textContent = 'Entrar';
	}
});
