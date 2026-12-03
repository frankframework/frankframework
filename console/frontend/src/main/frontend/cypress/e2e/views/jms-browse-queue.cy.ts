describe('JMS Browse Queue', () => {
  beforeEach(() => {
    cy.visit('/#/jms/browse-queue');
  });

  it('should be compliant with accessibility standards', () => {
    cy.getCompliance('JMS Browse Queue').assertCompliance();
  });
});
