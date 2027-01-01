// Original vector illustrations for the local product fixtures.
const tones: Record<string, string> = {
  wave: "#d9e4ff", orb: "#ffdbce", loop: "#e6ddff",
  arc: "#ffe9ae", field: "#d4edda", dot: "#dce5ea"
};

export function Art({sku}: {sku: string}) {
  return <div className="illustration" style={{background: tones[sku]}}>
    <svg viewBox="0 0 260 200" aria-hidden="true">
      <ellipse cx="130" cy="168" rx="70" ry="9" fill="#191947" opacity=".11"/>
      {sku === "wave" && <g transform="rotate(-14 130 100)">
        <rect x="76" y="29" width="112" height="144" rx="8" fill="#212985"/>
        <rect x="82" y="28" width="103" height="140" rx="6" fill="#fffdf6"/>
        <rect x="76" y="22" width="112" height="140" rx="6" fill="#4056f5"/>
        <path d="M89 22v140" stroke="#202fba" strokeWidth="2"/>
        {[0, 12, 24].map(n => <path key={n} d="M102 87q12 -17 24 0t24 0t24 0" fill="none"
          stroke="#c9f6c0" strokeWidth="6" transform={"translate(0 " + n + ")"}/>)}
        <rect x="103" y="43" width="28" height="5" fill="white"/>
      </g>}
      {sku === "orb" && <>
        <path d="M111 90h38l19 68q0 15 -38 15t-38 -15z" fill="#ee5838"/>
        <path d="M115 92h14l-6 75h-19z" fill="#ff8263"/>
        <circle cx="130" cy="72" r="54" fill="#fff8df"/>
        <circle cx="114" cy="52" r="24" fill="white" opacity=".75"/>
        <circle cx="144" cy="148" r="6" fill="#9c3424"/>
      </>}
      {sku === "loop" && <g transform="rotate(13 130 100)">
        <path d="M64 121v-29a66 66 0 0 1 132 0v29" fill="none" stroke="#292349" strokeWidth="17"/>
        <path d="M74 57a66 66 0 0 1 112 0" fill="none" stroke="#7160e5" strokeWidth="22" strokeLinecap="round"/>
        {[0,1].map(i => <g key={i} transform={i ? "translate(260 0) scale(-1 1)" : ""}>
          <rect x="47" y="95" width="49" height="70" rx="23" fill="#6951de"/>
          <rect x="74" y="90" width="27" height="81" rx="13" fill="#38305b"/>
          <circle cx="59" cy="130" r="5" fill="#c1b1ff"/>
        </g>)}
      </g>}
      {sku === "arc" && <>
        <circle cx="181" cy="106" r="32" stroke="#db8822" fill="none" strokeWidth="17"/>
        <path d="M63 59h112v79q0 31 -56 31t-56 -31z" fill="#ffb233"/>
        <ellipse cx="119" cy="59" rx="56" ry="15" fill="#fff4d8"/>
        <ellipse cx="119" cy="59" rx="46" ry="10" fill="#c67923"/>
        <path d="M85 141a34 34 0 1 1 68 0" stroke="#fff2c4" strokeWidth="11" fill="none"/>
      </>}
      {sku === "field" && <>
        <path d="M99 77V53a31 31 0 0 1 62 0v24" fill="none" stroke="#277455" strokeWidth="12"/>
        <path d="M67 62h126l9 104H58z" fill="#39956e"/>
        <path d="M90 62l-5 104m85 -104l5 104" stroke="#267a54" strokeWidth="4"/>
        <path d="M108 128q40 -4 44 -41q-48 0 -44 41" fill="#cdff92"/>
      </>}
      {sku === "dot" && <>
        <rect x="67" y="46" width="126" height="120" rx="42" fill="#354959"/>
        <circle cx="130" cy="106" r="49" fill="#25333d"/>
        <circle cx="130" cy="106" r="31" fill="#617687"/>
        <circle cx="130" cy="106" r="11" fill="#b0f6dd"/>
      </>}
    </svg>
  </div>;
}
