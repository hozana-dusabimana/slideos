// Evaluate an expression in the phone's SlideOS WebView: node cdp.mjs "<js>"
const list = await (await fetch('http://localhost:9333/json/list')).json();
const page = list.find(p => p.url.includes(process.env.PAGE || 'index.html')) || list[0];
const ws = new WebSocket(page.webSocketDebuggerUrl);
await new Promise(r => ws.onopen = r);
const logs = [];
ws.onmessage = m => {
  const d = JSON.parse(m.data);
  if (d.method === 'Runtime.exceptionThrown') logs.push('EXC ' + JSON.stringify(d.params.exceptionDetails).slice(0, 600));
  if (d.method === 'Runtime.consoleAPICalled') logs.push('LOG ' + d.params.args.map(a => a.value).join(' '));
  if (d.id === 2) {
    console.log(JSON.stringify(d.result.result.value ?? d.result, null, 1));
    if (logs.length) console.log(logs.join('\n'));
    ws.close();
  }
};
ws.send(JSON.stringify({ id: 1, method: 'Runtime.enable' }));
ws.send(JSON.stringify({ id: 2, method: 'Runtime.evaluate', params: { expression: process.argv[2], returnByValue: true, awaitPromise: true } }));
