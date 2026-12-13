import '@fontsource-variable/outfit';
import '@fontsource-variable/plus-jakarta-sans';
import '@fontsource-variable/jetbrains-mono';
import './ui/styles.css';
import { render } from 'preact';
import bankJson from './banks/us-nc.json';
import { type KeyValueStore, MemoryStore, Repository, STORAGE_PREFIX } from './data/repository';
import { parseBank } from './domain/bank';
import { ExamController } from './state/exam';
import { StudyController } from './state/study';
import { App } from './ui/App';
import { AppContext, type AppServices } from './ui/hooks';
import { initInstallPrompt } from './ui/install';
import { UpdatePrompt } from './ui/UpdatePrompt';

function openStorage(): KeyValueStore {
  try {
    const probe = `${STORAGE_PREFIX}probe`;
    localStorage.setItem(probe, '1');
    localStorage.removeItem(probe);
    return localStorage;
  } catch {
    // Storage disabled: run from memory; the repository flags it so the UI can warn.
    const store = new MemoryStore();
    store.setItem = () => {
      throw new Error('storage unavailable');
    };
    return store;
  }
}

const bank = parseBank(bankJson);
const repo = new Repository(bank, openStorage());
const services: AppServices = {
  repo,
  study: new StudyController(repo),
  exam: new ExamController(repo),
};

// Ask the browser not to evict progress under storage pressure, once there's progress to keep.
let askedToPersist = false;
repo.subscribe(() => {
  if (askedToPersist || !repo.hasData) return;
  askedToPersist = true;
  navigator.storage?.persist?.().catch(() => {});
});

// Another tab changed progress: pick it up.
window.addEventListener('storage', (e) => {
  if (e.key != null && !e.key.startsWith(STORAGE_PREFIX)) return;
  repo.reload();
  services.exam.restore();
  services.study.refreshIfIdle();
});

initInstallPrompt();

render(
  <AppContext.Provider value={services}>
    <App />
    <UpdatePrompt />
  </AppContext.Provider>,
  document.getElementById('app')!,
);
