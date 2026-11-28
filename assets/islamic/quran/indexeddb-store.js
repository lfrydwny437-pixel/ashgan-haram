const DATABASE_NAME = "ashgan-haram-islamic";
const DATABASE_VERSION = 1;
const STORE_NAME = "quran-chapters";

export function openQuranDatabase(indexedDBImpl = globalThis.indexedDB) {
  if (!indexedDBImpl) return Promise.reject(new Error("مرورگر از ذخیره‌سازی آفلاین پشتیبانی نمی‌کند."));
  return new Promise((resolve, reject) => {
    const request = indexedDBImpl.open(DATABASE_NAME, DATABASE_VERSION);
    request.onupgradeneeded = () => {
      const db = request.result;
      if (!db.objectStoreNames.contains(STORE_NAME)) {
        db.createObjectStore(STORE_NAME, { keyPath: "id" });
      }
    };
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error || new Error("Quran database could not be opened."));
    request.onblocked = () => reject(new Error("Quran database upgrade is blocked by another tab."));
  });
}

export function createQuranIndexedDbStore(dbPromise = openQuranDatabase()) {
  function run(mode, action) {
    return dbPromise.then((db) => new Promise((resolve, reject) => {
      const transaction = db.transaction(STORE_NAME, mode);
      const request = action(transaction.objectStore(STORE_NAME));
      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error || new Error("Quran storage request failed."));
      transaction.onabort = () => reject(transaction.error || new Error("Quran storage transaction aborted."));
    }));
  }

  return {
    getChapter: (id) => run("readonly", (store) => store.get(id)),
    putChapter: (record) => run("readwrite", (store) => store.put(record)).then(() => undefined),
    removeChapter: (id) => run("readwrite", (store) => store.delete(id)).then(() => undefined),
    listDownloaded: async () => (await run("readonly", (store) => store.getAll()))
      .map((record) => record.id).sort((a, b) => a - b),
    clear: () => run("readwrite", (store) => store.clear()).then(() => undefined),
    close: async () => (await dbPromise).close()
  };
}
