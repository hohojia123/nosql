(function () {
    'use strict';

    var TOKEN_KEY = 'nosql_token';
    var NICKNAME_KEY = 'nosql_nickname';

    function getToken() {
        return window.localStorage.getItem(TOKEN_KEY) || '';
    }

    function setToken(token, nickname) {
        window.localStorage.setItem(TOKEN_KEY, token || '');
        if (nickname) {
            window.localStorage.setItem(NICKNAME_KEY, nickname);
        }
    }

    function clearToken() {
        window.localStorage.removeItem(TOKEN_KEY);
        window.localStorage.removeItem(NICKNAME_KEY);
    }

    function getNickname() {
        return window.localStorage.getItem(NICKNAME_KEY) || '';
    }

    function fmt(value) {
        if (value === null || value === undefined || value === '') {
            return '空';
        }
        return String(value);
    }

    function esc(value) {
        return String(value === null || value === undefined ? '' : value)
            .replace(/[&<>"']/g, function (ch) {
                return {
                    '&': '&amp;',
                    '<': '&lt;',
                    '>': '&gt;',
                    '"': '&quot;',
                    "'": '&#39;'
                }[ch];
            });
    }

    function cell(value) {
        return esc(fmt(value));
    }

    function money(value) {
        if (value === null || value === undefined || value === '') {
            return '空';
        }
        var n = Number(value);
        return Number.isFinite(n) ? '¥' + n.toFixed(2) : esc(value);
    }

    function time(value) {
        if (!value) {
            return '空';
        }
        return esc(String(value).replace('T', ' ').slice(0, 19));
    }

    function friendly(msg, fallback) {
        var text = typeof msg === 'string' ? msg.trim() : '';
        return text && text.length <= 60 ? text : fallback;
    }

    function friendlyError(body) {
        var msg = body && typeof body.message === 'string' ? body.message : '';
        switch (body && body.code) {
            case 400:
                return friendly(msg, '填写的信息不完整或格式有误，请检查后再试');
            case 401:
                return friendly(msg, '登录已过期，请重新登录');
            case 403:
                return friendly(msg, '当前账号没有执行该操作的权限');
            case 404:
                return friendly(msg, '没有找到对应的数据');
            case 409:
                if (msg && msg.length <= 60 && !/constraint|foreign key|sql|duplicate/i.test(msg)) {
                    return msg.trim();
                }
                return '该操作与现有数据冲突，无法完成';
            case 500:
                return '服务暂时不可用，请稍后再试';
            default:
                return '操作失败，请稍后再试';
        }
    }

    async function request(path, options) {
        var opts = options || {};
        if (opts.body !== undefined && opts.body !== null && typeof opts.body !== 'string') {
            opts.body = JSON.stringify(opts.body);
        }
        if (opts.body === null) {
            delete opts.body;
        }
        opts.headers = Object.assign({ 'Content-Type': 'application/json' }, opts.headers || {});

        var token = getToken();
        if (token) {
            opts.headers.Authorization = 'Bearer ' + token;
        }

        var response;
        try {
            response = await fetch(path, opts);
        } catch (e) {
            throw new Error('无法连接服务，请确认应用已启动');
        }

        var body;
        try {
            body = await response.json();
        } catch (e) {
            throw new Error('服务返回异常，请稍后重试');
        }

        if (!body || typeof body.code !== 'number') {
            throw new Error('服务返回格式异常，请稍后重试');
        }
        if (body.code === 401 && path !== '/auth/login') {
            clearToken();
            window.location.href = '/login.html';
            throw new Error('登录已过期，请重新登录');
        }
        if (body.code !== 200) {
            throw new Error(friendlyError(body));
        }
        return body.data;
    }

    var api = {
        get: function (path) {
            return request(path);
        },
        post: function (path, data) {
            return request(path, { method: 'POST', body: data == null ? null : data });
        },
        put: function (path, data) {
            return request(path, { method: 'PUT', body: data == null ? null : data });
        },
        del: function (path) {
            return request(path, { method: 'DELETE' });
        }
    };

    var toastContainer = null;

    function toast(message, type, duration) {
        if (!toastContainer) {
            toastContainer = document.getElementById('toastContainer');
            if (!toastContainer) {
                toastContainer = document.createElement('div');
                toastContainer.id = 'toastContainer';
                toastContainer.className = 'toast-container';
                toastContainer.setAttribute('aria-live', 'polite');
                document.body.appendChild(toastContainer);
            }
        }

        var kind = type || 'info';
        var item = document.createElement('div');
        item.className = 'toast toast--' + kind;

        var icon = document.createElement('span');
        icon.className = 'toast__icon';
        icon.textContent = kind === 'success' ? '✓' : kind === 'error' ? '!' : 'i';

        var text = document.createElement('span');
        text.className = 'toast__text';
        text.textContent = message || '';

        item.appendChild(icon);
        item.appendChild(text);
        toastContainer.appendChild(item);

        var ms = duration || (kind === 'error' ? 4200 : 2600);
        window.setTimeout(function () {
            item.classList.add('toast--hide');
            window.setTimeout(function () {
                if (item.parentNode) {
                    item.parentNode.removeChild(item);
                }
            }, 220);
        }, ms);
    }

    function getQuery(name) {
        return new URLSearchParams(window.location.search).get(name);
    }

    async function withBusy(button, task) {
        if (!button) {
            return task();
        }
        var oldText = button.textContent;
        button.disabled = true;
        button.textContent = '处理中...';
        try {
            return await task();
        } finally {
            button.disabled = false;
            button.textContent = oldText;
        }
    }

    window.App = {
        api: api,
        toast: toast,
        fmt: fmt,
        esc: esc,
        cell: cell,
        money: money,
        time: time,
        getQuery: getQuery,
        withBusy: withBusy,
        getToken: getToken,
        setToken: setToken,
        clearToken: clearToken,
        getNickname: getNickname
    };
})();
