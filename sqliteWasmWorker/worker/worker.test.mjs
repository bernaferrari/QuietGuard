import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import test from 'node:test';
import vm from 'node:vm';

const workerPath = new URL('./worker.js', import.meta.url);

function makeSqlite() {
    const madeStatements = [];
    class Statement {
        constructor() {
            this.columnCount = 1;
            this.finalized = false;
            this.steps = 0;
            madeStatements.push(this);
        }
        reset() {}
        clearBindings() {}
        bind() {}
        step() {
            this.steps += 1;
            return this.steps === 1;
        }
        get() {
            return [null];
        }
        finalize() {
            this.finalized = true;
        }
    }
    class OpfsDb {
        constructor(fileName) {
            this.fileName = fileName;
            this.closed = false;
        }
        prepare() {
            return new Statement();
        }
        close() {
            this.closed = true;
        }
    }
    const sqlite = {
        oo1: {OpfsDb},
        capi: {
            sqlite3_bind_parameter_count: () => 0,
            sqlite3_column_name: () => 'value',
            sqlite3_column_type: () => 5,
        },
    };
    return {sqlite, madeStatements};
}

async function loadWorker({initialize = true} = {}) {
    const messages = [];
    const {sqlite, madeStatements} = makeSqlite();
    const context = vm.createContext({
        postMessage: message => messages.push(message),
        sqlite3InitModule: initialize
            ? async () => sqlite
            : async () => {
                  throw new Error('initialization failed');
              },
    });
    let source = readFileSync(workerPath, 'utf8').replace(
        /^import sqlite3InitModule from '@sqlite\.org\/sqlite-wasm';\n/m,
        '',
    );
    vm.runInContext(source, context, {filename: 'worker.js'});
    const send = (id, data) => context.onmessage({data: {id, data}});
    await new Promise(resolve => setImmediate(resolve));
    return {context, messages, send, sqlite, madeStatements};
}

test('accepts request id zero and returns a database handle', async () => {
    const worker = await loadWorker();
    worker.messages.length = 0;
    worker.send(0, {cmd: 'open', fileName: 'test.db'});
    assert.equal(worker.messages.length, 1);
    assert.equal(worker.messages[0].id, 0);
    assert.equal(worker.messages[0].data.databaseId, 0);
});

test('database close finalizes owning statements and returns one result', async () => {
    const worker = await loadWorker();
    worker.send(1, {cmd: 'open', fileName: 'test.db'});
    worker.send(2, {cmd: 'prepare', databaseId: 0, sql: 'select null'});
    assert.equal(worker.madeStatements.length, 1);
    worker.messages.length = 0;
    worker.send(3, {cmd: 'close', databaseId: 0});
    assert.equal(worker.messages.length, 1);
    assert.equal(worker.messages[0].id, 3);
    assert.equal(worker.messages[0].error, undefined);
    assert.equal(worker.madeStatements[0].finalized, true);
});

test('rejects ambiguous close requests and invalid shapes without hanging', async () => {
    const worker = await loadWorker();
    worker.messages.length = 0;
    worker.send(4, {cmd: 'close'});
    worker.send(5, null);
    worker.send(6, {cmd: 7});
    worker.send(7, {cmd: 'missing'});
    assert.equal(worker.messages.length, 4);
    assert.ok(worker.messages.every(message => typeof message.error === 'string'));
});

test('initialization failure rejects queued and future requests', async () => {
    const messages = [];
    const context = vm.createContext({
        postMessage: message => messages.push(message),
        sqlite3InitModule: async () => {
            throw new Error('initialization failed');
        },
    });
    const source = readFileSync(workerPath, 'utf8').replace(
        /^import sqlite3InitModule from '@sqlite\.org\/sqlite-wasm';\n/m,
        '',
    );
    vm.runInContext(source, context, {filename: 'worker.js'});
    context.onmessage({data: {id: 8, data: {cmd: 'open', fileName: 'test.db'}}});
    await new Promise(resolve => setImmediate(resolve));
    context.onmessage({data: {id: 9, data: {cmd: 'open', fileName: 'test.db'}}});
    assert.deepEqual(messages.map(message => message.id), [8, 9]);
    assert.ok(messages.every(message => message.error === 'initialization failed'));
});
