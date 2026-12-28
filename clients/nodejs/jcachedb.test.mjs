import assert from 'node:assert/strict';
import { JCacheClient } from './jcachedb.js';

const port = Number(process.env.JCACHEDB_TEST_PORT || '17379');
const client = new JCacheClient({ host: '127.0.0.1', port });

try {
  await client.connect();
  assert.equal(await client.ping(), 'PONG');
  assert.equal(await client.set('js_name', 'Krishna'), 'OK');
  assert.equal(await client.get('js_name'), 'Krishna');
  assert.equal(await client.setEx('js_otp', 60, '458921'), 'OK');
  assert.equal(await client.get('js_otp'), '458921');
  assert.equal(await client.increment('js_counter'), 1);
  assert.equal(await client.increment('js_counter'), 2);
  assert.equal(await client.delete('js_name'), true);
  assert.equal(await client.get('js_name'), null);
  assert.ok((await client.dbSize()) >= 2);

  assert.throws(() => client.set('bad', 'v\r\nFLUSHDB'), /CR or LF/);
  await assert.rejects(() => client.execute('PING\nFLUSHALL'), /CR or LF/);
  console.log('Node.js SDK live TCP integration tests PASSED');
} finally {
  client.close();
}
