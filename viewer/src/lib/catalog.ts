import { type InstalledCatalog, installCatalog } from './core';

/** Archivo que la corrida programada publica junto a la página. */
const PUBLISHED = './catalogos/v1.json';

/** Trae la última lista oficial. Sin internet, o si el archivo no sirve, la página sigue con la que trae adentro. */
export async function loadCatalog(): Promise<InstalledCatalog | null> {
  try {
    const response = await fetch(PUBLISHED);
    return response.ok ? installCatalog(await response.text()) : null;
  } catch {
    return null;
  }
}
