'use strict';

var images = [
  { asset: 'circle.jpg', name: '01-hinh-tron.jpg', mimeType: 'image/jpeg' },
  { asset: 'square.png', name: '02-hinh-vuong.png', mimeType: 'image/png' },
  { asset: 'triangle.png', name: '03-tam-giac.png', mimeType: 'image/png' }
];
var receipt = { asset: 'receipt.pdf', name: 'Biên nhận DV-001.pdf', mimeType: 'application/pdf' };

function resolveEntry(uri) {
  return new Promise(function (resolve, reject) {
    window.resolveLocalFileSystemURL(uri, resolve, reject);
  });
}

// APK assets are read-only. Copy them into the app's private cache on both platforms.
function materializeFile(fixture, cache) {
  var cacheName = 'davatar-demo-' + fixture.asset;
  return new Promise(function (resolve, reject) {
    cache.getFile(cacheName, { create: false }, resolve, function (err) {
      if (err.code !== window.FileError.NOT_FOUND_ERR) {
        reject(err);
        return;
      }
      resolveEntry(cordova.file.applicationDirectory + 'www/assets/' + fixture.asset)
        .then(function (source) {
          source.copyTo(cache, cacheName, resolve, reject);
        }, reject);
    });
  }).then(function (entry) {
    return { uri: entry.nativeURL, name: fixture.name, mimeType: fixture.mimeType };
  });
}

function shareOptions(kind) {
  if (kind === 'text') return Promise.resolve({ text: 'Hẹn gặp bạn lúc 9 giờ sáng thứ Hai!' });
  if (kind === 'link') {
    return Promise.resolve({ text: 'Mình gửi bạn tài liệu Cordova.', url: 'https://cordova.apache.org/docs/en/latest/?lang=en' });
  }
  if (!cordova.file || !window.resolveLocalFileSystemURL) {
    return Promise.reject(new Error('Cần cài cordova-plugin-file cho ứng dụng mẫu để mở tệp đính kèm.'));
  }
  var fixtures = { pdf: [receipt], image: [images[0]], gallery: images }[kind];
  return resolveEntry(cordova.file.cacheDirectory).then(function (cache) {
    return Promise.all(fixtures.map(function (fixture) { return materializeFile(fixture, cache); }));
  }).then(function (files) { return { files: files }; });
}

function describeError(err) {
  switch (err.code) {
    case 'BUSY': return 'Bảng chia sẻ đang mở. Hãy đóng bảng rồi thử lại.';
    case 'UNAVAILABLE': return 'Chưa thể mở bảng chia sẻ. Hãy quay lại ứng dụng và thử lại.';
    case 'FILE_UNREADABLE':
      return typeof err.index === 'number' ? 'Không thể đọc tệp thứ ' + (err.index + 1) + '.' : 'Không thể đọc tệp đính kèm.';
    default: return err.message || 'Không thể chuẩn bị nội dung chia sẻ (mã ' + err.code + ').';
  }
}

document.addEventListener('deviceready', function () {
  var actions = document.getElementById('actions');
  var status = document.getElementById('status');
  var opening = false;
  if (!cordova.plugins || !cordova.plugins.davatarShare) {
    status.textContent = 'Ứng dụng mẫu cần cài cordova-plugin-davatar-share.';
    return;
  }
  actions.disabled = false;
  status.textContent = '';
  Array.prototype.forEach.call(actions.querySelectorAll('button'), function (button) {
    button.addEventListener('click', function () {
      if (opening) return;
      opening = true;
      status.textContent = '';
      shareOptions(button.getAttribute('data-kind')).then(function (options) {
        options.anchor = button;
        return cordova.plugins.davatarShare.share(options);
      }).then(function () {
        opening = false;
        status.textContent = 'Đã mở bảng chia sẻ.';
      }, function (err) {
        opening = false;
        status.textContent = describeError(err);
      });
    });
  });
});
