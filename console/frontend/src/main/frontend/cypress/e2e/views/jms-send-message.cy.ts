describe('JMS Send Message', () => {
  beforeEach(() => {
    cy.visit('/#/jms/send-message');
  });

  it('should be compliant with accessibility standards', () => {
    cy.getCompliance('JMS Send Message').assertCompliance();
  });
});
