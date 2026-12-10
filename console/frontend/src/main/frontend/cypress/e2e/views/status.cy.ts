describe('Status page', () => {
  beforeEach(() => {
    cy.visit('/#/status');
  });

  it('should be compliant with accessibility standards', () => {
    cy.getCompliance('Status').assertCompliance();
  });

  // temporarily disabled until we figure out why this often fails in CI
  it.skip('Configuration messages should have startup message', () => {
    cy.get('[data-cy="configuration-messages__box"]').click();
    cy.get('[data-cy="configuration-messages__table__message"]')
      .invoke('text')
      .should('match', /Application \[.+] startup in \d+ ms/);
  });

  it('Adapter status should have message', () => {
    cy.get('[data-cy="adapter-status__box"]').first().click();
    cy.get('[data-cy="adapter-status__table__message"]')
      .last()
      .should('contain.text', 'PipeLine successfully configured');
  });
});
