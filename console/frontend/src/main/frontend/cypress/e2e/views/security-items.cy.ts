describe('Security Items', () => {
  beforeEach(() => {
    cy.visit('/#/security-items');
  });

  it('should be compliant with accessibility standards', () => {
    cy.getCompliance('Security Items').assertCompliance();
  });
});
