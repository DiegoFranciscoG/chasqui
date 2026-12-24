<script lang="ts">
import { type Suggestion, suggest } from '../lib/core';

/** Busca en los catálogos mientras la persona escribe. Lo que no está se puede agregar tal como lo escribió. */
interface Props {
  id: string;
  label: string;
  kind: 'medicine' | 'allergen' | 'condition';
  help?: string;
  onPick: (suggestion: Suggestion) => void;
}
let { id, label, kind, help, onPick }: Props = $props();
let query = $state('');
let typed = $derived(query.trim());
let found = $derived(typed.length > 1 ? suggest(kind, typed).slice(0, 5) : []);
let exact = $derived(found.some(({ concept }) => concept.text.toLowerCase() === typed.toLowerCase()));
const asWritten = (): Suggestion => ({ concept: { text: typed, system: null, code: null }, strengths: [] });

function pick(suggestion: Suggestion) {
  query = '';
  onPick(suggestion);
}
</script>

<div class="field">
  <label for={id}>{label}</label>
  <input
    {id}
    bind:value={query}
    autocomplete="off"
    spellcheck="false"
    maxlength="120"
    aria-describedby={help ? `${id}-help` : undefined}
    onkeydown={(event) => {
      if (event.key !== 'Enter' || !typed) return;
      event.preventDefault();
      pick(found[0] ?? asWritten());
    }}
  />
  {#if typed.length > 1}
    <ul aria-label="Sugerencias">
      {#each found as suggestion (suggestion.concept.code)}
        <li>
          <button type="button" onclick={() => pick(suggestion)}>
            {suggestion.concept.text}
            {#if suggestion.presentation}<small>{suggestion.presentation}</small>{/if}
          </button>
        </li>
      {/each}
      {#if !exact}
        <li><button type="button" class="own" onclick={() => pick(asWritten())}>Poner “{typed}” como lo escribí</button></li>
      {/if}
    </ul>
  {:else if help}
    <small id="{id}-help">{help}</small>
  {/if}
</div>

<style>
  ul {
    border: 2px solid var(--ink);
    border-top: 0;
    margin-top: -0.4rem;
    background: var(--paper);
    color: var(--ink);
  }
  li + li {
    border-top: 1px solid var(--line);
  }
  button {
    width: 100%;
    min-height: 2.9rem;
    padding: 0.5rem 0.85rem;
    border: 0;
    background: none;
    color: inherit;
    font: inherit;
    font-weight: 700;
    text-align: left;
    cursor: pointer;
  }
  button small {
    display: block;
    font-weight: 400;
  }
  button:hover {
    background: var(--panel);
  }
  .own {
    font-weight: 400;
  }
</style>
