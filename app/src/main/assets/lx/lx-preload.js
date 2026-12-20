/*
 * 最小 LX 音源运行时（测试版）。
 *
 * 只实现音源脚本最常用的契约：
 *   lx.send('inited', { sources })
 *   lx.on('request', handler)
 *   lx.request(url, options, callback)
 *   lx.utils.crypto / lx.utils.buffer
 *
 * 原生侧通过 __lx_native_call__(action, payload) 提供网络、MD5、AES、RSA、
 * Base64 和随机数能力；本文件负责把它们包装成 LX 脚本认识的对象。
 */
(function () {
  var nativeCall = globalThis.__lx_native_call__;
  /*
   * 一些新版音源脚本会直接用 Promise.any / Promise.allSettled，
   * 而项目里的 QuickJS 版本不一定带这两个 ES2021 API。缺了就补一个
   * 行为兼容的最小实现，避免脚本一加载或一解析就报 “not a function”。
   */
  if (typeof Promise.any !== 'function') {
    Promise.any = function (iterable) {
      return new Promise(function (resolve, reject) {
        var items = iterable || [];
        var errors = [];
        var remaining = items.length;
        if (!remaining) {
          var empty = new Error('All promises were rejected');
          empty.errors = [];
          reject(empty);
          return;
        }
        for (var i = 0; i < items.length; i++) {
          (function (index) {
            Promise.resolve(items[index]).then(resolve, function (err) {
              errors[index] = err;
              if (--remaining === 0) {
                var error = new Error('All promises were rejected');
                error.errors = errors;
                reject(error);
              }
            });
          })(i);
        }
      });
    };
  }
  if (typeof Promise.allSettled !== 'function') {
    Promise.allSettled = function (iterable) {
      return Promise.all((iterable || []).map(function (item) {
        return Promise.resolve(item).then(function (value) {
          return {status: 'fulfilled', value: value};
        }, function (reason) {
          return {status: 'rejected', reason: reason};
        });
      }));
    };
  }
  // 按脚本隔离 request handler：原实现是 handlers['request'] 单槽位，
  // 多条 LX 脚本都调用 on('request') 时后者覆盖前者，导致切到后面的源全失败。
  var handlers = {}; // scriptId -> { eventName: handler }
  var requestCallbacks = {};
  var requestSeq = 0;
  // 当前正在执行的脚本，send 的时候一起带给原生，方便把平台归到具体脚本上
  var currentScript = { id: '', name: '' };

  function stringify(value) {
    try {
      return JSON.stringify(value);
    } catch (e) {
      return '{}';
    }
  }

  function parse(text) {
    try {
      return JSON.parse(text || '{}');
    } catch (e) {
      return {};
    }
  }

  function utf8ToBytes(str) {
    var bytes = [];
    for (var i = 0; i < str.length; i++) {
      var c = str.charCodeAt(i);
      if (c < 0x80) {
        bytes.push(c);
      } else if (c < 0x800) {
        bytes.push(0xc0 | (c >> 6), 0x80 | (c & 0x3f));
      } else if (c >= 0xd800 && c <= 0xdbff && i + 1 < str.length) {
        var c2 = str.charCodeAt(++i);
        var cp = 0x10000 + ((c - 0xd800) << 10) + (c2 - 0xdc00);
        bytes.push(0xf0 | (cp >> 18), 0x80 | ((cp >> 12) & 0x3f), 0x80 | ((cp >> 6) & 0x3f), 0x80 | (cp & 0x3f));
      } else {
        bytes.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 0x3f), 0x80 | (c & 0x3f));
      }
    }
    return new Uint8Array(bytes);
  }

  function bytesToUtf8(bytes) {
    var out = '';
    for (var i = 0; i < bytes.length;) {
      var b = bytes[i++];
      if (b < 0x80) {
        out += String.fromCharCode(b);
      } else if (b < 0xe0) {
        out += String.fromCharCode(((b & 0x1f) << 6) | (bytes[i++] & 0x3f));
      } else if (b < 0xf0) {
        out += String.fromCharCode(((b & 0x0f) << 12) | ((bytes[i++] & 0x3f) << 6) | (bytes[i++] & 0x3f));
      } else {
        var cp = ((b & 0x07) << 18) | ((bytes[i++] & 0x3f) << 12) | ((bytes[i++] & 0x3f) << 6) | (bytes[i++] & 0x3f);
        cp -= 0x10000;
        out += String.fromCharCode(0xd800 + (cp >> 10), 0xdc00 + (cp & 0x3ff));
      }
    }
    return out;
  }

  function bytesToBinaryString(bytes) {
    var s = '';
    for (var i = 0; i < bytes.length; i++) s += String.fromCharCode(bytes[i] & 0xff);
    return s;
  }

  function binaryStringToBytes(s) {
    var out = new Uint8Array(s.length);
    for (var i = 0; i < s.length; i++) out[i] = s.charCodeAt(i) & 0xff;
    return out;
  }

  function toBytes(input) {
    if (input instanceof Uint8Array) return input;
    if (input && input.buffer) return new Uint8Array(input.buffer);
    if (typeof input === 'string') return utf8ToBytes(input);
    if (Object.prototype.toString.call(input) === '[object Array]') return new Uint8Array(input);
    return new Uint8Array(0);
  }

  function bytesToBase64(bytes) {
    return nativeCall('b64encode', bytesToBinaryString(toBytes(bytes)));
  }

  function base64ToBytes(text) {
    return binaryStringToBytes(nativeCall('b64decode', text || ''));
  }

  function bytesToHex(bytes) {
    var out = '';
    for (var i = 0; i < bytes.length; i++) {
      var h = bytes[i].toString(16);
      out += h.length < 2 ? '0' + h : h;
    }
    return out;
  }

  function hexToBytes(text) {
    var clean = String(text || '').replace(/[^0-9a-fA-F]/g, '');
    var out = new Uint8Array(Math.floor(clean.length / 2));
    for (var i = 0; i < out.length; i++) out[i] = parseInt(clean.substr(i * 2, 2), 16);
    return out;
  }

  var utils = {
    crypto: {
      md5: function (str) {
        // 不能做 URL 编码：md5 要的是原始字节的 UTF-8 表示，编码后结果就变了
        return nativeCall('md5', String(str));
      },
      aesEncrypt: function (buffer, mode, key, iv) {
        var out = nativeCall('aes', stringify({
          mode: mode,
          input: bytesToBase64(buffer),
          key: bytesToBase64(key),
          iv: iv ? bytesToBase64(iv) : ''
        }));
        return base64ToBytes(out);
      },
      rsaEncrypt: function (buffer, key) {
        var out = nativeCall('rsa', stringify({
          input: bytesToBase64(buffer),
          key: String(key)
        }));
        return base64ToBytes(out);
      },
      randomBytes: function (size) {
        return base64ToBytes(nativeCall('random', String(size)));
      }
    },
    buffer: {
      from: function (input, encoding) {
        var enc = String(encoding || 'utf8').toLowerCase();
        if (input instanceof Uint8Array) return input;
        if (typeof input !== 'string') return toBytes(input);
        if (enc === 'base64') return base64ToBytes(input);
        if (enc === 'hex') return hexToBytes(input);
        return utf8ToBytes(input);
      },
      bufToString: function (buf, format) {
        var fmt = String(format || 'utf8').toLowerCase();
        var bytes = toBytes(buf);
        if (fmt === 'binary') return bytesToBinaryString(bytes);
        if (fmt === 'hex') return bytesToHex(bytes);
        if (fmt === 'base64') return bytesToBase64(bytes);
        return bytesToUtf8(bytes);
      }
    }
  };

  var lx = {
    version: '2.0.0',
    env: 'mobile',
    EVENT_NAMES: {
      request: 'request',
      inited: 'inited',
      updateAlert: 'updateAlert'
    },
    currentScriptInfo: {
      name: 'LX Source',
      description: '',
      version: '',
      author: '',
      homepage: '',
      rawScript: ''
    },
    on: function (name, handler) {
      var sid = currentScript.id || '';
      if (!handlers[sid]) handlers[sid] = {};
      handlers[sid][String(name)] = handler;
    },
    send: function (name, data) {
      nativeCall('send', stringify({
        name: String(name),
        data: data,
        scriptId: currentScript.id,
        scriptName: currentScript.name
      }));
    },
    request: function (url, options, callback) {
      var requestKey = 'r' + (++requestSeq);
      if (typeof callback === 'function') requestCallbacks[requestKey] = callback;
      nativeCall('request', stringify({
        requestKey: requestKey,
        url: String(url),
        options: options || {}
      }));
      return function () {
        delete requestCallbacks[requestKey];
        nativeCall('cancel', requestKey);
      };
    },
    utils: utils
  };

  globalThis.lx = lx;

  /*
   * 原生侧在求值每条脚本之前调用，把脚本元信息塞进 lx.currentScriptInfo。
   * 有些脚本会读它来显示自己的名字/版本，也有脚本用它做灰度判断。
   */
  globalThis.__lx_set_script_info__ = function (json) {
    var info = parse(json);
    currentScript.id = info.id || '';
    currentScript.name = info.name || '';
    lx.currentScriptInfo = {
      name: info.name || 'LX Source',
      description: info.description || '',
      version: info.version || '',
      author: info.author || '',
      homepage: info.homepage || '',
      rawScript: ''
    };
    return null;
  };

  globalThis.__lx_response__ = function (requestKey, error, responseJson) {
    var callback = requestCallbacks[requestKey];
    delete requestCallbacks[requestKey];
    if (!callback) return Promise.resolve();
    if (error) {
      callback(new Error(String(error)), null, null);
      return Promise.resolve();
    }
    var response = parse(responseJson);
    callback(null, response, response.body);
    // 返回一个 promise，让原生侧 evaluate 后有机会把微任务排空
    return Promise.resolve();
  };

  function errorText(err) {
    return String(err && err.message ? err.message : err);
  }

  /*
   * 原生侧调用入口。
   *
   * 返回值有意义：同步结果当场回传，promise 结果把 then 链返回出去，
   * 让原生侧 evaluate 的微任务泵有机会把它跑完（QuickJS 不会自动执行 job）。
   */
  globalThis.__lx_dispatch__ = function (action, infoJson, requestKey, scriptId) {
    var bucket = (scriptId && handlers[scriptId]) || handlers[''] || {};
    var handler = bucket['request'];
    if (typeof handler !== 'function') {
      // 兼容老脚本：没走 __lx_set_script_info__ 时扫一遍所有 handler
      for (var k in handlers) {
        if (handlers[k] && typeof handlers[k]['request'] === 'function') {
          handler = handlers[k]['request'];
          break;
        }
      }
    }
    if (typeof handler !== 'function') {
      nativeCall('result', stringify({ requestKey: requestKey, error: 'Request event is not defined' }));
      return null;
    }
    var data = parse(infoJson);
    var ret;
    try {
      ret = handler(data);
    } catch (err) {
      nativeCall('result', stringify({ requestKey: requestKey, error: errorText(err) }));
      return null;
    }
    if (ret && typeof ret.then === 'function') {
      return ret.then(function (result) {
        nativeCall('result', stringify({ requestKey: requestKey, data: result }));
      }, function (err) {
        nativeCall('result', stringify({ requestKey: requestKey, error: errorText(err) }));
      });
    }
    nativeCall('result', stringify({ requestKey: requestKey, data: ret }));
    return null;
  };
})();
