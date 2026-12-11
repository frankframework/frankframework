import './commands';
import 'cypress-accessibility-checker';

Cypress.on('uncaught:exception', (error, _runnable) => {
  // console.debug('Uncaught exception:', error.name, '\n', error.message);
  if (error.message.includes('> ResizeObserver loop completed with undelivered notifications')) return false;
  // Ignore monaco-editor uncaught exceptions (thanks Microsoft)
  if (error.name === 'TypeError' && error.message === 'Property descriptor must be an object, got undefined')
    return false;
  return;
});
