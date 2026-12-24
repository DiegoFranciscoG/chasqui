<script lang="ts">
import type { Snippet } from 'svelte';
import type { Section } from '../lib/format';
import { cord } from '../lib/wool';

/** Una parte de la ficha: su cuerda de lana y un nudo por cada dato. Sin datos, la cuerda cuelga lisa. */
interface Props {
  section: Section;
  /** La mira su dueño y no el médico: el aviso lleva el mismo consejo que en la app. */
  own?: boolean;
  onRemove?: (id: string) => void;
  children?: Snippet;
}
let { section, own = false, onRemove, children }: Props = $props();
let wool = $derived(cord(section.id));
</script>

<section
  aria-labelledby={section.id}
  style:--color="var(--{section.id})"
  style:--length="url({wool.length})"
  style:--knot="url({wool.knot})"
  style:--end="url({wool.end})"
>
  <h2 id={section.id}>{section.title}</h2>
  {#if section.lines.length}
    <ul>
      {#each section.lines as line (line.id)}
        <li class={{ past: line.past }}>
          <h3>{line.title}</h3>
          {#if line.detail}<p class={{ strong: line.strong }}>{line.detail}</p>{/if}
          {#if line.code}<p class="code">{line.code}</p>{/if}
          {#if line.report}
            <p class="report">
              {line.report.text}. {#if own}No dejes la medicina por tu cuenta, pregúntale a tu médico.{/if}
              <a href={line.report.url} rel="external">Leer el reporte</a>
            </p>
          {/if}
          {#if onRemove}
            <button type="button" onclick={() => onRemove(line.id)}>Quitar<span class="visually-hidden"> {line.title}</span></button>
          {/if}
        </li>
      {/each}
    </ul>
  {:else}
    <p class="empty">{section.empty}</p>
  {/if}
  {@render children?.()}
</section>

<style>
  section {
    --u: 5.2px;
    --lane: calc(7.4 * var(--u));
    position: relative;
    padding: 2.6rem 0 calc(8 * var(--u)) calc(var(--lane) + 0.75rem);
  }
  /* La cuerda baja por todo el alto de la parte y termina en la punta deshilachada. */
  section::before,
  section::after {
    content: '';
    position: absolute;
    left: calc(1.2 * var(--u));
    width: calc(5 * var(--u));
  }
  section::before {
    top: -1.1rem;
    bottom: calc(6.7 * var(--u));
    background: var(--length) bottom center / 100% auto repeat-y;
  }
  section::after {
    bottom: 0;
    height: calc(6.8 * var(--u));
    background: var(--end) center / 100% 100% no-repeat;
  }
  h2 {
    position: relative;
    min-height: 1.2em;
    margin-bottom: 0.7rem;
    color: var(--color);
    font-size: 1.3rem;
    line-height: 1.08;
    overflow-wrap: anywhere;
  }
  /* Nudo con que la cuerda se ata a la principal. */
  h2::before {
    top: calc(-2.6rem - 4.6 * var(--u));
  }
  h2::before,
  li::before {
    content: '';
    position: absolute;
    left: calc(-0.75rem - var(--lane));
    width: var(--lane);
    height: calc(7.8 * var(--u));
    background: var(--knot) center / 100% 100% no-repeat;
  }
  li {
    position: relative;
    min-height: calc(8.6 * var(--u));
    padding: 0.6rem 0 0.75rem;
    break-inside: avoid;
  }
  li::before {
    top: 0.05rem;
  }
  @media (prefers-color-scheme: dark) {
    section::before,
    section::after,
    h2::before,
    li::before {
      filter: brightness(1.35);
    }
  }
  li.past::before {
    display: none;
  }
  h3 {
    font-size: 1.12rem;
    font-weight: 700;
    line-height: 1.25;
  }
  .past h3 {
    color: var(--soft);
    font-weight: 500;
  }
  p {
    color: var(--soft);
    line-height: 1.4;
  }
  .strong {
    color: var(--color);
    font-weight: 700;
  }
  .code {
    font-size: 0.88rem;
  }
  .report {
    margin-top: 0.35rem;
    color: var(--allergies);
    font-size: 0.98rem;
  }
  li button {
    min-height: 2.75rem;
    padding: 0;
    border: 0;
    background: none;
    color: var(--ink);
    font: inherit;
    font-weight: 700;
    text-decoration: underline;
    text-underline-offset: 0.2em;
    cursor: pointer;
  }
  .empty {
    min-height: calc(6 * var(--u));
  }
</style>
