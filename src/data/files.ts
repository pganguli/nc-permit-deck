import type { QuestionBank } from '../domain/bank';
import type { Question } from '../domain/models';

/** Builds the Anki package in the browser. sql.js (≈700 KB of WebAssembly) loads only when asked. */
export async function buildAnkiBlob(bank: QuestionBank, questions: readonly Question[]): Promise<Blob> {
  const [{ default: initSqlJs }, { default: wasmUrl }, { buildAnkiPackage }] = await Promise.all([
    import('sql.js'),
    import('sql.js/dist/sql-wasm-browser.wasm?url'),
    import('./ankiPackage'),
  ]);
  const SQL = await initSqlJs({ locateFile: () => wasmUrl });
  const bytes = await buildAnkiPackage(SQL, bank, questions, Date.now());
  return new Blob([bytes as BlobPart], { type: 'application/octet-stream' });
}

/**
 * Hands a file to the learner: the share sheet on phones (so it can go straight to AnkiDroid or
 * Files), a download elsewhere. Resolves false if the learner cancelled sharing.
 */
export async function deliverFile(blob: Blob, fileName: string): Promise<boolean> {
  const file = new File([blob], fileName, { type: blob.type || 'application/octet-stream' });
  const touch = window.matchMedia?.('(pointer: coarse)').matches;
  if (touch && navigator.canShare?.({ files: [file] })) {
    try {
      await navigator.share({ files: [file], title: fileName });
      return true;
    } catch (e) {
      if ((e as DOMException)?.name === 'AbortError') return false;
      // Fall through to a download if sharing failed for another reason.
    }
  }
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = fileName;
  document.body.append(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 30_000);
  return true;
}

export function readFileAsText(file: File): Promise<string> {
  return file.text();
}
