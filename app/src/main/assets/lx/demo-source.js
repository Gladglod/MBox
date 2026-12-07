/*
 * 内置 LX 演示音源（测试版）。
 *
 * 它只做两件事：声明自己支持哪些音源/音质，以及在收到 musicUrl 请求时
 * 返回一个公开的示例音频地址。用来验证「入口 → 播放页 → LX 运行时 → 播放器」
 * 这条链路，不代表真实音源能力。
 */
lx.send('inited', {
  sources: {
    demo: {
      type: 'music',
      actions: ['musicUrl'],
      qualitys: ['128k', '320k']
    }
  }
});

lx.on('request', function (data) {
  if (data.action !== 'musicUrl') {
    throw new Error('unsupported action: ' + data.action);
  }
  var id = data.info && data.info.musicInfo ? data.info.musicInfo.id : '';
  var urls = {
    'lx-demo-1': 'https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3',
    'lx-demo-2': 'https://www.soundhelix.com/examples/mp3/SoundHelix-Song-2.mp3'
  };
  var url = urls[id];
  if (!url) throw new Error('unknown demo track: ' + id);
  return url;
});
