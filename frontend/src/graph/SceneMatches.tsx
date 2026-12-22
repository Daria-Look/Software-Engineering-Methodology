import { dateTime } from '../format'
import { useLoad } from '../hooks'
import type { NodeRef } from '../model'
import { Wait } from '../ui/common'

interface Match {
  id: number
  address: string
  observedAt?: string
  byCoordinates: boolean
}

export function SceneMatches({ base, evidenceId, choose }: {
  base: string; evidenceId: number; choose: (target: NodeRef) => void
}) {
  const state = useLoad<Match[]>(base + '/graph/scene-matches?evidenceId=' + evidenceId)
  if (state.error) return <Wait state={state} />
  if (!state.data?.length) return null
  return <div className="detail-block scene-matches">
    <strong>Возможные связи с местами осмотра</strong>
    {state.data.map(scene => <div key={scene.id} className="relation-head">
      <div>
        <a href={'#' + base + '/materials/scenes/' + scene.id}>{scene.address}</a>
        <small>{scene.byCoordinates ? 'Совпадают координаты' : 'Совпадает адрес'}
          {scene.observedAt && ' · ' + dateTime(scene.observedAt)}</small>
      </div>
      <button type="button" onClick={() => choose({ type: 'LOCATION', id: scene.id })}>Связать</button>
    </div>)}
  </div>
}
