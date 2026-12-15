/**
 * @format
 */

import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import App from '../App';

test('renders the home screen with both modes', async () => {
  let renderer: ReactTestRenderer.ReactTestRenderer | undefined;
  await ReactTestRenderer.act(() => {
    renderer = ReactTestRenderer.create(<App />);
  });
  const root = renderer!.root;
  expect(
    root.findAllByProps({ testID: 'start-as-host' }).length,
  ).toBeGreaterThan(0);
  expect(
    root.findAllByProps({ testID: 'join-as-client' }).length,
  ).toBeGreaterThan(0);
});
