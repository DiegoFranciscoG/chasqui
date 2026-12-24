import type { CategoryId } from './format';

/** Piezas de lana dibujadas con `art/quipu.py`: un tramo que se repite, un nudo y una punta por cada color. */
const files = import.meta.glob<string>('../../../art/piezas/*.webp', { eager: true, import: 'default', query: '?url' });

const url = (name: string): string => {
  const file = files[`../../../art/piezas/${name}.webp`];
  if (!file) throw new Error(`Falta la pieza ${name}`);
  return file;
};

const NAMES: Record<CategoryId, string> = {
  allergies: 'alergias',
  medications: 'medicinas',
  conditions: 'problemas',
  results: 'examenes',
  immunizations: 'vacunas',
};

export const mainCord = url('principal_tramo');

export const cord = (id: CategoryId) => ({
  length: url(`${NAMES[id]}_tramo`),
  knot: url(`${NAMES[id]}_nudo`),
  end: url(`${NAMES[id]}_punta`),
});
