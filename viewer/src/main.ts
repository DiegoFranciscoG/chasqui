import '@fontsource-variable/atkinson-hyperlegible-next/wght.css';
import '@fontsource/special-gothic-expanded-one/400.css';
import './app.css';
import { mount } from 'svelte';
import App from './App.svelte';

const target = document.getElementById('app');
if (!target) throw new Error('Falta el contenedor de la página');
mount(App, { target });

if (import.meta.env.PROD && 'serviceWorker' in navigator) {
  void navigator.serviceWorker.register('./sw.js');
}
