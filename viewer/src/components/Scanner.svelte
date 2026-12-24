<script lang="ts">
import { onMount } from 'svelte';
import { CameraError, watchCamera } from '../lib/scan';

interface Props {
  onCode: (text: string) => void;
  onClose: () => void;
  onFailure: (message: string) => void;
}
let { onCode, onClose, onFailure }: Props = $props();
let video: HTMLVideoElement;

onMount(() => {
  let stop: (() => void) | null = null;
  let closed = false;
  watchCamera(video, onCode)
    .then((off) => {
      if (closed) off();
      else stop = off;
    })
    .catch((error) => onFailure(error instanceof CameraError ? error.message : 'No se pudo usar la cámara.'));
  return () => {
    closed = true;
    stop?.();
  };
});
</script>

<main>
  <h1>Apunta al cuadro</h1>
  <p>Súbele el brillo al teléfono del paciente y llena la imagen con el código. Se abre solo.</p>
  <!-- svelte-ignore a11y_media_has_caption -->
  <video bind:this={video} playsinline muted></video>
  <button class="button" onclick={onClose}>Volver</button>
</main>

<style>
  main {
    display: grid;
    gap: 0.9rem;
    justify-items: start;
    max-width: 46rem;
    margin: 0 auto;
    padding: 1.5rem 1.25rem 3rem;
  }
  h1 {
    font-size: clamp(2.2rem, 6vw, 3.6rem);
  }
  video {
    width: 100%;
    aspect-ratio: 4 / 3;
    background: #000;
    object-fit: cover;
  }
</style>
