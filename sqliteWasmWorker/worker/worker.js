import sqlite3InitModule from '@sqlite.org/sqlite-wasm';

let sqlite3 = null;
let initializationError = null;

const databases = new Map();
const statements = new Map();

let nextDatabaseId = 0;
let nextStatementId = 0;

function postResult(id, data) {
    if (id != null) {
        postMessage({'id': id, 'data': data});
    }
}

function postError(id, error) {
    if (id != null) {
        postMessage({'id': id, 'error': error?.message ?? String(error)});
    }
}

function openRequest(id, requestData) {
    try {
        const newDatabaseId = nextDatabaseId++;
        const newDatabase = new sqlite3.oo1.OpfsDb(requestData.fileName);
        databases.set(newDatabaseId, newDatabase);
        postResult(id, {'databaseId': newDatabaseId});
    } catch (error) {
        postError(id, error);
    }
}

function prepareRequest(id, requestData) {
    try {
        const database = databases.get(requestData.databaseId);
        if (!database) {
            postError(id, "Invalid database ID: " + requestData.databaseId);
            return;
        }
        const newStatementId = nextStatementId++;
        const resultData = {
            'statementId': newStatementId,
            'parameterCount': 0,
            'columnNames': []
        };
        const statement = database.prepare(requestData.sql);
        statements.set(newStatementId, {
            statement: statement,
            databaseId: requestData.databaseId,
        });
        resultData.parameterCount = sqlite3.capi.sqlite3_bind_parameter_count(statement);
        for (let i = 0; i < statement.columnCount; i++) {
            resultData.columnNames.push(sqlite3.capi.sqlite3_column_name(statement, i));
        }
        postResult(id, resultData);
    } catch (error) {
        postError(id, error);
    }
}

function stepRequest(id, requestData) {
    const entry = statements.get(requestData.statementId);
    if (!entry) {
        postError(id, "Invalid statement ID: " + requestData.statementId);
        return;
    }
    if (!Array.isArray(requestData.bindings)) {
        postError(id, "Invalid request, 'bindings' must be an array.");
        return;
    }
    const statement = entry.statement;
    try {
        const resultData = {
            'rows': [],
            'columnTypes': []
        };
        statement.reset();
        statement.clearBindings();
        for (let i = 0; i < requestData.bindings.length; i++) {
            statement.bind(i + 1, requestData.bindings[i]);
        }
        while (statement.step()) {
            if (!resultData.columnTypes.length) {
                for (let i = 0; i < statement.columnCount; i++) {
                    resultData.columnTypes.push(sqlite3.capi.sqlite3_column_type(statement, i));
                }
            }
            resultData.rows.push(statement.get([]));
        }
        postResult(id, resultData);
    } catch (error) {
        postError(id, error);
    }
}

function closeStatement(statementId) {
    const entry = statements.get(statementId);
    if (!entry) {
        return "Invalid statement ID: " + statementId;
    }
    let failure = null;
    try {
        entry.statement.finalize();
    } catch (error) {
        failure = error?.message ?? String(error);
    }
    statements.delete(statementId);
    return failure;
}

function closeDatabase(databaseId) {
    const database = databases.get(databaseId);
    if (!database) {
        return "Invalid database ID: " + databaseId;
    }
    let failure = null;
    for (const [statementId, entry] of statements) {
        if (entry.databaseId !== databaseId) {
            continue;
        }
        try {
            entry.statement.finalize();
        } catch (error) {
            failure ??= error?.message ?? String(error);
        }
        statements.delete(statementId);
    }
    try {
        database.close();
    } catch (error) {
        failure ??= error?.message ?? String(error);
    }
    databases.delete(databaseId);
    return failure;
}

function closeRequest(id, requestData) {
    const hasStatement = requestData.statementId != null;
    const hasDatabase = requestData.databaseId != null;
    if (hasStatement === hasDatabase) {
        postError(id, "Invalid close request: identify exactly one database or statement.");
        return;
    }
    const failure = hasStatement
        ? closeStatement(requestData.statementId)
        : closeDatabase(requestData.databaseId);
    if (failure) {
        postError(id, failure);
    } else {
        postResult(id, {});
    }
}

const commandMap = {
    'open': openRequest,
    'prepare': prepareRequest,
    'step': stepRequest,
    'close': closeRequest,
};

function handleMessage(e) {
    const requestMsg = e?.data;
    if (requestMsg?.data == null || typeof requestMsg.data.cmd !== 'string') {
        postError(requestMsg?.id, "Invalid request shape: expected data.cmd to be a string.");
        return;
    }
    if (initializationError) {
        postError(requestMsg.id, initializationError);
        return;
    }
    const command = requestMsg.data.cmd;
    if (!Object.hasOwn(commandMap, command)) {
        postError(requestMsg.id, "Invalid request, unknown command: '" + command + "'.");
        return;
    }
    commandMap[command](requestMsg.id, requestMsg.data);
}

const messageQueue = [];
onmessage = (e) => {
    if (!sqlite3 && !initializationError) {
        messageQueue.push(e);
    } else {
        handleMessage(e);
    }
};

sqlite3InitModule().then(instance => {
    sqlite3 = instance;
    while (messageQueue.length > 0) {
        handleMessage(messageQueue.shift());
    }
}, error => {
    initializationError = error?.message ?? String(error);
    while (messageQueue.length > 0) {
        const requestMsg = messageQueue.shift()?.data;
        postError(requestMsg?.id, initializationError);
    }
});
