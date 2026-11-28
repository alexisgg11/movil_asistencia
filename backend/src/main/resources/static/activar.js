const form = document.querySelector('form');
const status = document.querySelector('#status');
const instructions = document.querySelector('#instructions');
const fragment = location.hash.slice(1);
if (location.hash) history.replaceState(null, '', location.pathname);
if (document.body.classList.contains('success')) {
    document.querySelector('#title').textContent = 'Cuenta activada';
    instructions.hidden = true;
} else if (document.body.classList.contains('closed')) {
    instructions.hidden = true;
} else {
    const token = form.elements.namedItem('token');
    if (/^[A-Za-z0-9_-]{43}$/.test(fragment)) token.value = fragment;
    form.hidden = !token.value;
    if (form.hidden) status.textContent = 'Abre el enlace que recibiste en tu correo.';
    else if (!status.textContent.trim()) status.hidden = true;
}
