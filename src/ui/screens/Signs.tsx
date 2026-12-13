import { useEffect, useRef } from 'preact/hooks';
import { SIGN_INFO } from '../../domain/signs';
import { Card } from '../components';
import { hasInAppHistory, navigate, useServices } from '../hooks';
import { Icon } from '../icons';
import { RoadSign } from '../RoadSign';

export function SignsScreen() {
  const { repo } = useServices();
  const bank = repo.bank;
  const headingRef = useRef<HTMLHeadingElement>(null);
  useEffect(() => headingRef.current?.focus(), []);

  const back = () => {
    // Return to wherever the learner came from inside the app; otherwise go Home.
    if (hasInAppHistory()) history.back();
    else navigate('home');
  };

  return (
    <div class="signs">
      <header class="top-bar">
        <button type="button" class="icon-btn" aria-label="Back" onClick={back}>
          <Icon name="arrowBack" />
        </button>
        <h1 class="title-lg navy" tabIndex={-1} ref={headingRef}>
          Signs &amp; key numbers
        </h1>
      </header>
      <div class="screen stack-12">
        {bank.keyFacts.length > 0 && (
          <div class="card card-navy pad-16 stack-6">
            <h2 class="title-lg">Key handbook numbers</h2>
            <ul class="facts">
              {bank.keyFacts.map((f) => (
                <li key={f} class="body-sm">
                  {f}
                </li>
              ))}
            </ul>
          </div>
        )}
        <h2 class="title-lg navy spaced-top">Handbook traffic signs</h2>
        {bank.signTexts.map(([sign, text]) => (
          <Card key={sign} class="pad-14 sign-row">
            <RoadSign sign={sign} size={74} showText />
            <div class="stack-2 grow">
              <h3 class="title-sm navy">{SIGN_INFO[sign].label}</h3>
              <p class="label-mono accent">{SIGN_INFO[sign].shapeAndColor}</p>
              <p class="body-sm muted">{text.meaning}</p>
            </div>
          </Card>
        ))}
      </div>
    </div>
  );
}
