'use strict';

var exec = require('cordova/exec');

function shareError(code, message, index) {
    var error = new Error(message);
    error.code = code;
    if (typeof index === 'number') error.index = index;
    return error;
}

function normalizeFile(file, index) {
    if (!file || typeof file.uri !== 'string' ||
            !/^(file:\/\/\/|content:\/\/[^/]+)/i.test(file.uri) || /[\u0000-\u001f]/.test(file.uri)) {
        throw shareError('INVALID_ARGUMENT', 'Expected a local file URI or Android content URI.', index);
    }
    var result = { uri: file.uri };
    if (file.name !== undefined) {
        if (typeof file.name !== 'string' || !file.name.trim() || file.name === '.' || file.name === '..' ||
                /[/\\\u0000-\u001f\u007f]/.test(file.name)) {
            throw shareError('INVALID_ARGUMENT', 'Expected a file name without path separators.', index);
        }
        result.name = file.name;
    }
    if (file.mimeType !== undefined) {
        if (typeof file.mimeType !== 'string' ||
                !/^[a-z0-9][a-z0-9!#$&^_.+-]*\/[a-z0-9][a-z0-9!#$&^_.+-]*$/i.test(file.mimeType)) {
            throw shareError('INVALID_ARGUMENT', 'Expected a MIME type such as image/jpeg.', index);
        }
        result.mimeType = file.mimeType.toLowerCase();
    }
    return result;
}

function anchorRect(element) {
    if (!element || element.isConnected === false || typeof element.getBoundingClientRect !== 'function') return;
    var view = element.ownerDocument && element.ownerDocument.defaultView;
    if (!view) return;
    var rect = element.getBoundingClientRect();
    var viewport = view.visualViewport;
    var anchor = {
        x: rect.left - (viewport ? viewport.offsetLeft : 0),
        y: rect.top - (viewport ? viewport.offsetTop : 0),
        width: rect.width,
        height: rect.height,
        viewportWidth: viewport ? viewport.width : view.innerWidth,
        viewportHeight: viewport ? viewport.height : view.innerHeight
    };
    if (Number.isFinite(anchor.x) && Number.isFinite(anchor.y) &&
            [anchor.width, anchor.height, anchor.viewportWidth, anchor.viewportHeight].every(function (n) {
                return Number.isFinite(n) && n > 0;
            })) return anchor;
}

function normalize(options) {
    if (!options || typeof options !== 'object' || Array.isArray(options)) {
        throw shareError('INVALID_ARGUMENT', 'Expected share options.');
    }
    var result = { files: [] };
    if (options.text !== undefined) {
        if (typeof options.text !== 'string') throw shareError('INVALID_ARGUMENT', 'Expected text to be a string.');
        if (options.text.trim()) result.text = options.text;
    }
    if (options.url !== undefined) {
        var link;
        if (typeof options.url === 'string' && /^https?:\/\//i.test(options.url) &&
                !/[\s\\]/.test(options.url)) {
            try { link = new URL(options.url); } catch (_) { /* Invalid URL handled below. */ }
        }
        if (!link || !link.hostname) throw shareError('INVALID_ARGUMENT', 'Expected an absolute HTTP(S) URL.');
        result.url = options.url;
    }
    if (options.files !== undefined) {
        if (!Array.isArray(options.files)) throw shareError('INVALID_ARGUMENT', 'Expected files to be an array.');
        for (var i = 0; i < options.files.length; i++) {
            result.files.push(normalizeFile(options.files[i], i));
        }
    }
    if (!result.text && !result.url && !result.files.length) {
        throw shareError('INVALID_ARGUMENT', 'Supply text, a URL, or at least one file.');
    }
    var anchor = anchorRect(options.anchor);
    if (anchor) result.anchor = anchor;
    return result;
}

exports.share = function share(options) {
    return new Promise(function (resolve, reject) {
        var payload = normalize(options);
        function fail(reason) {
            var message = reason && reason.message || (typeof reason === 'string' && reason) || 'Could not open the share sheet.';
            reject(shareError(reason && reason.code || 'UNAVAILABLE', message, reason && reason.index));
        }
        try {
            exec(resolve, fail, 'DavatarShare', 'share', [payload]);
        } catch (error) {
            fail(error);
        }
    });
};
