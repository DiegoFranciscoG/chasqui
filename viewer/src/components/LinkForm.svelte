<script lang="ts">
import type { LinkInfo } from '../lib/core';

interface Props {
  link: LinkInfo;
  failure: string | null;
  busy: boolean;
  onOpen: (recipient: string, passcode: string) => void;
  onClose: () => void;
}
let { link, failure, busy, onOpen, onClose }: Props = $props();
let recipient = $state('');
let passcode = $state('');
let ready = $derived(recipient.trim() !== '' && (!link.passcodeRequired || passcode !== ''));
</script>

<main>
  <h1>¿Quién pregunta?</h1>
  <form
    onsubmit={(event) => {
      event.preventDefault();
      if (ready) onOpen(recipient, passcode);
    }}
  >
    <div class="field">
      <label for="recipient">Tu nombre y dónde atiendes</label>
      <input id="recipient" bind:value={recipient} autocomplete="name" maxlength="120" />
      <small>Le aparecerá a tu paciente junto con la hora. Por ejemplo: Dra. Vera, Centro de Salud 1.</small>
    </div>
    {#if link.passcodeRequired}
      <div class="field">
        <label for="passcode">Código de acceso</label>
        <input id="passcode" bind:value={passcode} autocomplete="off" spellcheck="false" maxlength="64" />
        <small>Pídeselo a tu paciente en persona o por teléfono.</small>
      </div>
    {/if}
    {#if failure}<p class="alarm" role="alert">{failure}</p>{/if}
    <div class="actions">
      <button class="button primary" disabled={!ready || busy}>{busy ? 'Abriendo' : 'Abrir ficha'}</button>
      <button type="button" class="button" onclick={onClose}>Volver</button>
    </div>
  </form>
</main>

<style>
  main {
    max-width: 40rem;
    margin: 0 auto;
    padding: clamp(1.5rem, 5vw, 3.5rem) 1.25rem 3rem;
  }
  h1 {
    margin-bottom: 1.6rem;
    font-size: clamp(2.2rem, 6vw, 3.6rem);
  }
  form {
    display: grid;
    gap: 1.4rem;
  }
  .actions {
    display: flex;
    gap: 0.75rem;
  }
</style>
