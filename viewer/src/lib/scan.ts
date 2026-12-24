import { prepareZXingModule, type ReaderOptions, readBarcodes } from 'zxing-wasm/reader';
import wasmUrl from 'zxing-wasm/reader/zxing_reader.wasm?url';

// El lector viaja con la página: por defecto esta biblioteca lo descargaría de otro servidor.
prepareZXingModule({ overrides: { locateFile: () => wasmUrl } });

const OPTIONS: ReaderOptions = { formats: ['QRCode'], tryHarder: true, maxNumberOfSymbols: 1 };

/** Texto del primer código QR de la imagen, o null si no hay ninguno. */
export async function readQr(image: Blob | ImageData): Promise<string | null> {
  const [found] = await readBarcodes(image, OPTIONS);
  return found?.isValid ? found.text : null;
}

export class CameraError extends Error {}

/** Enciende la cámara y lee cuadros hasta encontrar un código. Devuelve la función que la apaga. */
export async function watchCamera(video: HTMLVideoElement, onCode: (text: string) => void): Promise<() => void> {
  const stream = await openCamera();
  video.srcObject = stream;
  await video.play();
  const canvas = document.createElement('canvas');
  const context = canvas.getContext('2d', { willReadFrequently: true });
  let running = true;

  const tick = async () => {
    while (running && context) {
      if (video.videoWidth > 0) {
        canvas.width = video.videoWidth;
        canvas.height = video.videoHeight;
        context.drawImage(video, 0, 0);
        const text = await readQr(context.getImageData(0, 0, canvas.width, canvas.height));
        if (text && running) onCode(text);
      }
      await new Promise((resolve) => setTimeout(resolve, 120));
    }
  };
  void tick();

  return () => {
    running = false;
    for (const track of stream.getTracks()) track.stop();
    video.srcObject = null;
  };
}

async function openCamera(): Promise<MediaStream> {
  if (!navigator.mediaDevices?.getUserMedia)
    throw new CameraError('Este navegador no deja usar la cámara. Sube una foto del código.');
  try {
    // El código de una ficha completa tiene 137 cuadros por lado: hace falta buena resolución.
    return await navigator.mediaDevices.getUserMedia({
      video: { facingMode: 'environment', width: { ideal: 1920 }, height: { ideal: 1080 } },
    });
  } catch (error) {
    const denied = error instanceof DOMException && error.name === 'NotAllowedError';
    throw new CameraError(
      denied
        ? 'La cámara está bloqueada para esta página. Permítela en el navegador o sube una foto del código.'
        : 'No se encontró una cámara. Sube una foto del código.',
    );
  }
}
